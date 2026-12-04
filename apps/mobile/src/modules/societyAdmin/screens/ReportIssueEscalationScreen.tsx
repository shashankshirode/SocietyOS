import { useCallback, useEffect, useState } from "react";
import { ActivityIndicator, Image, Modal, Platform, Pressable, ScrollView, Text, View } from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";
import * as ImagePicker from "expo-image-picker";
import * as DocumentPicker from "expo-document-picker";
import { AppHeader } from "../../../shared/components/AppHeader";
import { AppCard } from "../../../shared/cards/AppCard";
import { AppButton } from "../../../shared/components/AppButton";
import { FormField } from "../../../shared/forms/FormField";
import { StatusBadge } from "../../../shared/components/StatusBadge";
import { FilterChips } from "../../../shared/lists/FilterChips";
import { EmptyState } from "../../../shared/feedback/EmptyState";
import { Colors } from "../../../shared/constants/colors";
import { AppAlert } from "../../../ui/modal/AppAlert";
import { useAuthSession } from "../../../core/auth/useAuthSession";
import { adminApiSource } from "../data/admin.apiSource";
import { styles } from "../styles/screens/ReportIssueEscalationScreen.styles";

interface EvidenceDraft {
    id: string;
    fileName: string;
    mimeType: string;
    kind: "SCREENSHOT" | "DOCUMENT";
    sizeBytes?: number;
    dataUri?: string;
    localUri?: string;
}

const ISSUE_TYPE_OPTIONS = [
    { label: "Bug", value: "BUG" },
    { label: "Escalation", value: "ESCALATION" },
    { label: "Feature Req.", value: "FEATURE_REQUEST" },
    { label: "Hardware", value: "HARDWARE_ISSUE" },
    { label: "Billing Dispute", value: "BILLING_DISPUTE" },
    { label: "Support", value: "SUPPORT" },
];

const MODULE_AREA_OPTIONS = [
    { label: "General", value: "GENERAL" },
    { label: "Gate & Security", value: "GATE_SECURITY" },
    { label: "Billing & Ledger", value: "BILLING_LEDGER" },
    { label: "Documents Vault", value: "DOCUMENTS_VAULT" },
    { label: "Hardware / ANPR", value: "HARDWARE_ANPR" },
    { label: "App UI", value: "APP_UI" },
];

const PRIORITY_OPTIONS = [
    { label: "Urgent (P1)", value: "URGENT" },
    { label: "High (P2)", value: "HIGH" },
    { label: "Medium (P3)", value: "MEDIUM" },
    { label: "Low (P4)", value: "LOW" },
];

function statusBadgeType(status: string): "success" | "warning" | "danger" | "info" | "neutral" {
    const normalized = status.toUpperCase();
    if (normalized === "RESOLVED" || normalized === "CLOSED") return "success";
    if (normalized === "ESCALATED") return "danger";
    if (normalized === "IN_PROGRESS") return "warning";
    return "info";
}

function priorityBadgeType(priority: string): "success" | "warning" | "danger" | "info" | "neutral" {
    const normalized = priority.toUpperCase();
    if (normalized === "URGENT") return "danger";
    if (normalized === "HIGH") return "warning";
    return "neutral";
}

function mapCategoryFromIssueType(issueType: string): string {
    switch (issueType) {
        case "HARDWARE_ISSUE":
            return "HARDWARE";
        case "BILLING_DISPUTE":
            return "BILLING";
        case "ESCALATION":
            return "COMPLIANCE";
        default:
            return "TECHNICAL";
    }
}

export function ReportIssueEscalationScreen({ navigation }: {
    navigation: {
        goBack: () => void;
    };
}) {
    const { session } = useAuthSession();
    const [tickets, setTickets] = useState<ReadonlyArray<JsonObject>>([]);
    const [loadingTickets, setLoadingTickets] = useState(true);
    const [submitting, setSubmitting] = useState(false);

    const [issueType, setIssueType] = useState("BUG");
    const [moduleArea, setModuleArea] = useState("GENERAL");
    const [priority, setPriority] = useState("HIGH");
    const [subject, setSubject] = useState("");
    const [description, setDescription] = useState("");
    const [stepsToReproduce, setStepsToReproduce] = useState("");
    const [evidences, setEvidences] = useState<EvidenceDraft[]>([]);

    const [selectedTicket, setSelectedTicket] = useState<JsonObject | null>(null);
    const [commentDraft, setCommentDraft] = useState("");
    const [postingComment, setPostingComment] = useState(false);

    const loadTickets = useCallback(async () => {
        setLoadingTickets(true);
        try {
            const rows = await adminApiSource.listPlatformEscalationTickets();
            setTickets(rows);
        } catch (err) {
            AppAlert.alert("Could Not Load Tickets", (err as Error).message || "Please try again.");
        } finally {
            setLoadingTickets(false);
        }
    }, []);

    useEffect(() => {
        void loadTickets();
    }, [loadTickets]);

    const handleAttachScreenshot = async () => {
        try {
            const result = await ImagePicker.launchImageLibraryAsync({
                mediaTypes: ["images"],
                base64: true,
                quality: 0.6,
            });
            if (result.canceled || !result.assets?.[0]) {
                return;
            }
            const asset = result.assets[0];
            const mimeType = asset.mimeType || "image/jpeg";
            const fileName = asset.fileName || `screenshot_${Date.now()}.jpg`;
            const sizeBytes = asset.fileSize ?? 0;
            if (sizeBytes > 1_200_000) {
                AppAlert.alert(
                    "Screenshot Too Large",
                    "Please pick an image under 1.2 MB so evidence uploads reliably.",
                );
                return;
            }
            const dataUri = asset.base64 ? `data:${mimeType};base64,${asset.base64}` : undefined;
            setEvidences((prev) => [
                ...prev.slice(0, 4),
                {
                    id: `ev-${Date.now()}`,
                    fileName,
                    mimeType,
                    kind: "SCREENSHOT",
                    sizeBytes,
                    ...(dataUri ? { dataUri } : {}),
                    localUri: asset.uri,
                },
            ]);
        } catch (err) {
            AppAlert.alert("Image Picker Error", (err as Error).message || "Unable to pick screenshot.");
        }
    };

    const handleAttachDocument = async () => {
        try {
            const result = await DocumentPicker.getDocumentAsync({
                type: ["application/pdf", "text/*", "image/*"],
                copyToCacheDirectory: true,
            });
            if (result.canceled || !result.assets?.[0]) {
                return;
            }
            const asset = result.assets[0];
            setEvidences((prev) => [
                ...prev.slice(0, 4),
                {
                    id: `doc-${Date.now()}`,
                    fileName: asset.name || `attachment_${Date.now()}`,
                    mimeType: asset.mimeType || "application/octet-stream",
                    kind: "DOCUMENT",
                    sizeBytes: asset.size ?? 0,
                    localUri: asset.uri,
                },
            ]);
        } catch (err) {
            AppAlert.alert("Document Picker Error", (err as Error).message || "Unable to attach file.");
        }
    };

    const handleRemoveEvidence = (id: string) => {
        setEvidences((prev) => prev.filter((item) => item.id !== id));
    };

    const handleSubmitIssue = async () => {
        if (!subject.trim()) {
            AppAlert.alert("Summary Required", "Please enter a clear issue summary (like a JIRA ticket title).");
            return;
        }
        if (!description.trim() || description.trim().length < 10) {
            AppAlert.alert(
                "Description Required",
                "Please describe the observed vs. expected behaviour in at least 10 characters.",
            );
            return;
        }

        setSubmitting(true);
        try {
            const environmentInfo = [
                `Platform: ${Platform.OS} ${String(Platform.Version)}`,
                `Role: ${session?.role ?? "SOCIETY_ADMIN"}`,
                session?.societyName ? `Society: ${session.societyName}` : null,
            ]
                .filter(Boolean)
                .join(" | ");

            const created = await adminApiSource.createPlatformEscalationTicket({
                subject: subject.trim(),
                issueType,
                moduleArea,
                priority,
                category: mapCategoryFromIssueType(issueType),
                description: description.trim(),
                ...(stepsToReproduce.trim() ? { stepsToReproduce: stepsToReproduce.trim() } : {}),
                environmentInfo,
                evidences: evidences.map((item) => ({
                    fileName: item.fileName,
                    mimeType: item.mimeType,
                    kind: item.kind,
                    sizeBytes: item.sizeBytes ?? 0,
                    ...(item.dataUri ? { dataUri: item.dataUri } : {}),
                })),
            });

            setSubject("");
            setDescription("");
            setStepsToReproduce("");
            setEvidences([]);
            await loadTickets();
            const createdNumber = String(created.ticket_number ?? created.ticketNumber ?? "");
            AppAlert.alert(
                "Escalation Logged",
                `Ticket ${createdNumber} has been sent to the Product Owner with your description and evidence.`,
            );
        } catch (err) {
            AppAlert.alert("Submission Failed", (err as Error).message || "Unable to log product escalation.");
        } finally {
            setSubmitting(false);
        }
    };

    const handlePostComment = async () => {
        if (!selectedTicket?.id || !commentDraft.trim()) {
            return;
        }
        setPostingComment(true);
        try {
            const updated = await adminApiSource.addPlatformTicketComment(
                String(selectedTicket.id),
                commentDraft.trim(),
            );
            setCommentDraft("");
            setSelectedTicket(updated);
            setTickets((prev) =>
                prev.map((row) => (String(row.id) === String(updated.id) ? updated : row)),
            );
        } catch (err) {
            AppAlert.alert("Comment Failed", (err as Error).message || "Unable to post reply.");
        } finally {
            setPostingComment(false);
        }
    };

    const selectedEvidences = Array.isArray(selectedTicket?.evidences)
        ? (selectedTicket?.evidences as ReadonlyArray<JsonObject>)
        : [];
    const selectedComments = Array.isArray(selectedTicket?.comments)
        ? (selectedTicket?.comments as ReadonlyArray<JsonObject>)
        : [];

    return (
        <SafeAreaView style={styles.safeArea}>
            <AppHeader
                title="Report Issue / Escalate"
                subtitle="Raise JIRA-style bugs & evidence to Product Owner"
                showBack
                onBack={() => navigation.goBack()}
            />

            <ScrollView contentContainerStyle={styles.scrollContent} keyboardShouldPersistTaps="handled">
                <AppCard style={styles.card}>
                    <View style={styles.sectionHeaderRow}>
                        <Text style={styles.sectionTitle}>Log Product Owner Escalation</Text>
                        <StatusBadge label="Direct JIRA Queue" type="info" />
                    </View>
                    <Text style={styles.sectionSubtitle}>
                        Report app bugs, gate hardware faults, billing discrepancies, or product escalations directly to the Product Owner team with screenshots and reproduction steps.
                    </Text>

                    <Text style={styles.fieldLabel}>Issue Type</Text>
                    <FilterChips options={ISSUE_TYPE_OPTIONS} selected={issueType} onChange={setIssueType} />

                    <Text style={styles.fieldLabel}>Impacted Module</Text>
                    <FilterChips options={MODULE_AREA_OPTIONS} selected={moduleArea} onChange={setModuleArea} />

                    <Text style={styles.fieldLabel}>Severity / Priority</Text>
                    <FilterChips options={PRIORITY_OPTIONS} selected={priority} onChange={setPriority} />

                    <FormField
                        label="Issue Summary"
                        required
                        placeholder="e.g., Gate barrier webhook timeout during visitor check-in"
                        value={subject}
                        onChangeText={setSubject}
                    />

                    <FormField
                        label="Detailed Description (Observed vs Expected)"
                        required
                        multiline
                        numberOfLines={4}
                        placeholder="Explain what happened, which unit/gate/screen was affected, and what you expected..."
                        value={description}
                        onChangeText={setDescription}
                    />

                    <FormField
                        label="Steps to Reproduce (Optional)"
                        multiline
                        numberOfLines={3}
                        placeholder="1. Open Gate Console -> 2. Scan visitor QR -> 3. Boom barrier fails to trigger"
                        value={stepsToReproduce}
                        onChangeText={setStepsToReproduce}
                    />

                    <Text style={styles.fieldLabel}>Evidences & Attachments (up to 5 files)</Text>
                    <View style={styles.attachRow}>
                        <View style={styles.attachBtnWrap}>
                            <AppButton
                                title="Attach Screenshot"
                                variant="outline"
                                compact
                                onPress={handleAttachScreenshot}
                            />
                        </View>
                        <View style={styles.attachBtnWrap}>
                            <AppButton
                                title="Attach PDF / Log"
                                variant="outline"
                                compact
                                onPress={handleAttachDocument}
                            />
                        </View>
                    </View>

                    {evidences.length > 0 && (
                        <View style={styles.evidenceList}>
                            {evidences.map((item) => (
                                <View key={item.id} style={styles.evidenceItem}>
                                    {item.kind === "SCREENSHOT" && (item.dataUri || item.localUri) ? (
                                        <Image
                                            source={{ uri: item.dataUri || item.localUri }}
                                            style={styles.evidenceThumb}
                                            resizeMode="cover"
                                        />
                                    ) : null}
                                    <View style={styles.evidenceMeta}>
                                        <Text style={styles.evidenceName} numberOfLines={1}>
                                            {item.fileName}
                                        </Text>
                                        <Text style={styles.evidenceSub}>
                                            {item.kind} • {item.sizeBytes ? `${Math.max(1, Math.round(item.sizeBytes / 1024))} KB` : "Ready"}
                                        </Text>
                                    </View>
                                    <Pressable
                                        onPress={() => handleRemoveEvidence(item.id)}
                                        style={styles.removeBtn}
                                    >
                                        <Text style={styles.removeBtnText}>Remove</Text>
                                    </Pressable>
                                </View>
                            ))}
                        </View>
                    )}

                    <View style={styles.submitWrap}>
                        <AppButton
                            title={submitting ? "Submitting Ticket..." : "Submit Issue to Product Owner"}
                            onPress={handleSubmitIssue}
                            loading={submitting}
                            disabled={submitting}
                            fullWidth
                        />
                    </View>
                </AppCard>

                <View style={styles.sectionHeaderRow}>
                    <Text style={styles.sectionTitle}>Raised Escalations ({tickets.length})</Text>
                    <AppButton title="Refresh" variant="ghost" compact onPress={loadTickets} />
                </View>

                {loadingTickets ? (
                    <View style={styles.centered}>
                        <ActivityIndicator size="large" color={Colors.primary} />
                    </View>
                ) : tickets.length === 0 ? (
                    <EmptyState
                        icon="complaint"
                        title="No Escalations Raised Yet"
                        description="Any bugs, hardware issues, or support escalations raised by your society appear here with live status updates from the Product Owner."
                    />
                ) : (
                    tickets.map((ticket) => {
                        const tNumber = String(ticket.ticket_number ?? ticket.ticketNumber ?? "SOS-TKT");
                        const tStatus = String(ticket.status ?? "OPEN");
                        const tPriority = String(ticket.priority ?? "MEDIUM");
                        const tIssueType = String(ticket.issue_type ?? ticket.issueType ?? "SUPPORT");
                        const tModule = String(ticket.module_area ?? ticket.moduleArea ?? "GENERAL");
                        const tResolution = ticket.resolution_summary ?? ticket.resolutionNotes;
                        const evidenceArr = Array.isArray(ticket.evidences) ? ticket.evidences : [];
                        const commentsArr = Array.isArray(ticket.comments) ? ticket.comments : [];
                        return (
                            <Pressable
                                key={String(ticket.id ?? tNumber)}
                                onPress={() => setSelectedTicket(ticket)}
                            >
                                <AppCard style={styles.ticketCard}>
                                    <View style={styles.ticketHeaderRow}>
                                        <View style={styles.ticketKeyRow}>
                                            <Text style={styles.ticketNumberText}>{tNumber}</Text>
                                            <StatusBadge label={tIssueType} type="info" />
                                            <StatusBadge label={tPriority} type={priorityBadgeType(tPriority)} />
                                        </View>
                                        <StatusBadge label={tStatus} type={statusBadgeType(tStatus)} />
                                    </View>
                                    <Text style={styles.ticketSubject}>{String(ticket.subject ?? "")}</Text>
                                    <Text style={styles.ticketDesc} numberOfLines={3}>
                                        {String(ticket.description ?? tResolution ?? "Submitted to Product Owner queue.")}
                                    </Text>
                                    <View style={styles.ticketMetaRow}>
                                        <Text style={styles.ticketMetaText}>
                                            Module: {tModule}
                                        </Text>
                                        <Text style={styles.ticketMetaText}>
                                            {evidenceArr.length} evidence • {commentsArr.length} replies
                                        </Text>
                                    </View>
                                </AppCard>
                            </Pressable>
                        );
                    })
                )}
            </ScrollView>

            <Modal
                visible={selectedTicket !== null}
                transparent
                animationType="fade"
                onRequestClose={() => setSelectedTicket(null)}
            >
                <View style={styles.modalOverlay}>
                    <View style={styles.modalCard}>
                        <View style={styles.sectionHeaderRow}>
                            <Text style={styles.ticketNumberText}>
                                {String(selectedTicket?.ticket_number ?? selectedTicket?.ticketNumber ?? "")} • {String(selectedTicket?.issue_type ?? selectedTicket?.issueType ?? "SUPPORT")}
                            </Text>
                            <StatusBadge
                                label={String(selectedTicket?.status ?? "OPEN")}
                                type={statusBadgeType(String(selectedTicket?.status ?? "OPEN"))}
                            />
                        </View>
                        <Text style={styles.sectionTitle}>{String(selectedTicket?.subject ?? "")}</Text>

                        <ScrollView contentContainerStyle={styles.modalScroll}>
                            <View style={styles.detailBox}>
                                <Text style={styles.detailLabel}>Description</Text>
                                <Text style={styles.detailBody}>
                                    {String(selectedTicket?.description || "No detailed description provided.")}
                                </Text>
                                {(selectedTicket?.steps_to_reproduce ?? selectedTicket?.stepsToReproduce) ? (
                                    <>
                                        <Text style={styles.detailLabel}>Steps to Reproduce</Text>
                                        <Text style={styles.detailBody}>
                                            {String(selectedTicket?.steps_to_reproduce ?? selectedTicket?.stepsToReproduce)}
                                        </Text>
                                    </>
                                ) : null}
                                {(selectedTicket?.resolution_summary ?? selectedTicket?.resolutionNotes) ? (
                                    <>
                                        <Text style={styles.detailLabel}>Product Owner Resolution Note</Text>
                                        <Text style={styles.detailBody}>
                                            {String(selectedTicket?.resolution_summary ?? selectedTicket?.resolutionNotes)}
                                        </Text>
                                    </>
                                ) : null}
                            </View>

                            {selectedEvidences.length > 0 && (
                                <View style={styles.detailBox}>
                                    <Text style={styles.detailLabel}>
                                        Attached Evidences ({selectedEvidences.length})
                                    </Text>
                                    {selectedEvidences.map((ev, index) => (
                                        <View key={`${String(ev.fileName ?? "ev")}-${index}`}>
                                            <Text style={styles.detailBody}>
                                                • {String(ev.fileName ?? "Evidence")} ({String(ev.kind ?? "FILE")})
                                            </Text>
                                            {typeof ev.dataUri === "string" && ev.dataUri.startsWith("data:image") ? (
                                                <Image
                                                    source={{ uri: ev.dataUri }}
                                                    style={styles.evidencePreviewImg}
                                                    resizeMode="contain"
                                                />
                                            ) : null}
                                        </View>
                                    ))}
                                </View>
                            )}

                            <View style={styles.detailBox}>
                                <Text style={styles.detailLabel}>
                                    Thread & Updates ({selectedComments.length})
                                </Text>
                                {selectedComments.length === 0 ? (
                                    <Text style={styles.detailBody}>
                                        No replies yet. Add context or wait for the Product Owner response.
                                    </Text>
                                ) : (
                                    selectedComments.map((c, idx) => (
                                        <View key={`${String(c.id ?? idx)}`} style={styles.commentBubble}>
                                            <Text style={styles.commentAuthor}>
                                                {String(c.authorName ?? c.authorRole ?? "User")}
                                            </Text>
                                            <Text style={styles.commentMessage}>
                                                {String(c.message ?? "")}
                                            </Text>
                                            {c.createdAt ? (
                                                <Text style={styles.commentTime}>
                                                    {String(c.createdAt)}
                                                </Text>
                                            ) : null}
                                        </View>
                                    ))
                                )}
                            </View>

                            <FormField
                                label="Add Reply / Follow-up"
                                multiline
                                numberOfLines={2}
                                placeholder="Provide extra details or confirm resolution..."
                                value={commentDraft}
                                onChangeText={setCommentDraft}
                            />
                        </ScrollView>

                        <View style={styles.modalActions}>
                            <AppButton
                                title="Close"
                                variant="ghost"
                                compact
                                onPress={() => {
                                    setSelectedTicket(null);
                                    setCommentDraft("");
                                }}
                            />
                            <AppButton
                                title={postingComment ? "Sending..." : "Post Reply"}
                                compact
                                loading={postingComment}
                                disabled={postingComment || !commentDraft.trim()}
                                onPress={handlePostComment}
                            />
                        </View>
                    </View>
                </View>
            </Modal>
        </SafeAreaView>
    );
}
