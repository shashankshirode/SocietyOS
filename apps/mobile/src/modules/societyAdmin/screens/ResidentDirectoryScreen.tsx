import { useCallback, useEffect, useState } from "react";
import { ActivityIndicator, FlatList, Modal, ScrollView, Text, View } from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";
import Animated, { FadeInLeft } from "react-native-reanimated";
import { Colors } from "../../../shared/constants/colors";
import { AppHeader } from "../../../shared/components/AppHeader";
import { AppCard } from "../../../shared/cards/AppCard";
import { AppButton } from "../../../shared/components/AppButton";
import { FormField } from "../../../shared/forms/FormField";
import { StatusBadge } from "../../../shared/components/StatusBadge";
import { SearchBar } from "../../../shared/lists/SearchBar";
import { FilterChips } from "../../../shared/lists/FilterChips";
import { EmptyState } from "../../../shared/feedback/EmptyState";
import { WarningBanner } from "../../../shared/feedback/WarningBanner";
import { AppAlert } from "../../../ui/modal/AppAlert";
import { runtimePolicy } from "../../../core/config/runtimePolicy";
import { adminApiSource } from "../data/admin.apiSource";
import { useAdminResidents } from "../data/useAdminResidents";
import type { AdminResident } from "../../../shared/types/admin.types";
import { styles } from "../styles/screens/ResidentDirectoryScreen.styles";
import { useMessages as useGeneratedUiMessages } from "../../../messages/useMessages";

const MEMBER_ROLE_CHIPS = [
    { label: 'Owner', value: 'OWNER' },
    { label: 'Tenant', value: 'TENANT' },
    { label: 'Family', value: 'FAMILY' },
    { label: 'Guard', value: 'GUARD' },
    { label: 'Staff', value: 'STAFF' },
];

const DOC_CATEGORY_CHIPS = [
    { label: 'Owner KYC', value: 'OWNER_KYC' },
    { label: 'Tenant KYC', value: 'TENANT_KYC' },
    { label: 'Rent Agreement', value: 'RENT_AGREEMENT' },
    { label: 'Police Verif.', value: 'POLICE_VERIFICATION' },
];

export function ResidentDirectoryScreen({ navigation }: {
    navigation: {
        navigate: (route: string, params?: JsonObject) => void;
        goBack: () => void;
    };
}) {
    const localizedUiText = useGeneratedUiMessages().uiLiterals;
    const { data: residents = [], isLoading, error, refetch } = useAdminResidents();
    const [search, setSearch] = useState('');
    const [selectedRole, setSelectedRole] = useState('ALL');
    const [createModalVisible, setCreateModalVisible] = useState(false);
    const [docModalResident, setDocModalResident] = useState<AdminResident | null>(null);
    const [submitting, setSubmitting] = useState(false);
    const [verificationDocs, setVerificationDocs] = useState<ReadonlyArray<JsonObject>>([]);

    const [newMember, setNewMember] = useState({
        fullName: '',
        mobileNumber: '',
        email: '',
        role: 'OWNER',
        unitNumber: '',
    });

    const [docForm, setDocForm] = useState({
        title: 'Aadhaar & Address Proof',
        category: 'OWNER_KYC',
        fileName: 'kyc_verification_doc.txt',
        contentText: 'Verified resident identity & address proof submitted via Society Admin office.',
    });

    const loadVerificationQueue = useCallback(async () => {
        if (!runtimePolicy.isApiMode()) {
            return;
        }
        try {
            const rows = await adminApiSource.getDocumentVerificationQueue();
            setVerificationDocs(Array.isArray(rows) ? rows.slice(0, 5) : []);
        } catch {
            // Keep UI clean if running without API or permissions
        }
    }, []);

    useEffect(() => {
        void loadVerificationQueue();
    }, [loadVerificationQueue]);

    const roles = ['ALL', 'OWNER', 'TENANT', 'FAMILY'];
    const filtered = residents.filter(r => {
        const matchesSearch = r.name.toLowerCase().includes(search.toLowerCase()) ||
            r.unitNumber.toLowerCase().includes(search.toLowerCase());
        const matchesRole = selectedRole === 'ALL' || r.role.includes(selectedRole);
        return matchesSearch && matchesRole;
    });

    const getKycBadgeType = (status: string) => {
        switch (status) {
            case 'VERIFIED': return 'success';
            case 'PENDING':
            case 'PENDING_VERIFICATION':
            case 'FLAGGED': return 'warning';
            case 'REJECTED': return 'danger';
            default: return 'neutral';
        }
    };

    const handleCreateResident = async () => {
        if (!newMember.fullName.trim() || newMember.mobileNumber.trim().length < 10) {
            AppAlert.alert('Missing Information', 'Enter resident full name and 10-digit mobile number.');
            return;
        }
        setSubmitting(true);
        try {
            if (runtimePolicy.isApiMode()) {
                await adminApiSource.createResident({
                    fullName: newMember.fullName.trim(),
                    mobileNumber: newMember.mobileNumber.trim(),
                    role: newMember.role,
                    ...(newMember.email.trim() ? { email: newMember.email.trim() } : {}),
                    ...(newMember.unitNumber.trim() ? { unitNumber: newMember.unitNumber.trim() } : {}),
                });
            }
            setCreateModalVisible(false);
            setNewMember({ fullName: '', mobileNumber: '', email: '', role: 'OWNER', unitNumber: '' });
            await refetch();
            AppAlert.alert('Member Account Ready', `${newMember.fullName} can now sign in with mobile OTP.`);
        } catch (err) {
            AppAlert.alert('Create Failed', err instanceof Error ? err.message : 'Unable to generate user');
        } finally {
            setSubmitting(false);
        }
    };

    const handleUploadMemberDocument = async () => {
        if (!docModalResident) return;
        setSubmitting(true);
        try {
            if (runtimePolicy.isApiMode()) {
                const uploaded = await adminApiSource.uploadResidentDocument(docModalResident.id, {
                    title: docForm.title.trim() || 'Member Document',
                    category: docForm.category,
                    fileName: docForm.fileName.trim() || 'member_doc.txt',
                    mimeType: docForm.fileName.endsWith('.pdf') ? 'application/pdf' : 'text/plain',
                    contentBase64: docForm.contentText,
                });
                const docId = String(uploaded.id ?? '');
                AppAlert.alert(
                    'Document Encrypted & Queued',
                    `Uploaded on behalf of ${docModalResident.name}. Background verification checks are running (Doc ID: ${docId.slice(0, 8)}).`,
                );
            }
            setDocModalResident(null);
            await Promise.all([refetch(), loadVerificationQueue()]);
        } catch (err) {
            AppAlert.alert('Upload Failed', err instanceof Error ? err.message : 'Unable to add document');
        } finally {
            setSubmitting(false);
        }
    };

    const handleRunVerificationNow = async (documentId: string) => {
        try {
            await adminApiSource.verifyDocumentNow(documentId);
            await loadVerificationQueue();
        } catch (err) {
            AppAlert.alert('Verification Error', err instanceof Error ? err.message : 'Unable to run verification');
        }
    };

    const renderResidentItem = ({ item, index }: {
        item: AdminResident;
        index: number;
    }) => (<Animated.View entering={FadeInLeft.delay(index * 30).duration(300)}>
      <AppCard style={styles.card}>
        <View style={styles.headerRow}>
          <Text style={styles.name}>{item.name}</Text>
          <StatusBadge label={item.role} type="info"/>
        </View>
        <Text style={styles.unitLabel}>{localizedUiText.m_4e545960f1bf + " "}{item.unitNumber} ({item.wing})</Text>
        
        <View style={styles.detailsBox}>
          <View style={styles.detailRow}>
            <Text style={styles.detailLbl}>{localizedUiText.m_6a8c4e0e0703}</Text>
            <Text style={styles.detailVal}>{item.mobileMasked}</Text>
          </View>
          <View style={styles.detailRow}>
            <Text style={styles.detailLbl}>{localizedUiText.m_17507dcf8457}</Text>
            <Text style={styles.detailVal}>{item.emailMasked}</Text>
          </View>
          <View style={styles.detailRow}>
            <Text style={styles.detailLbl}>{localizedUiText.m_a20969304997}</Text>
            <StatusBadge label={item.kycStatus} type={getKycBadgeType(item.kycStatus)} style={styles.smallBadge}/>
          </View>
          <View style={styles.detailRow}>
            <Text style={styles.detailLbl}>Document Flag</Text>
            <StatusBadge label={item.documentStatus || 'PENDING'} type={getKycBadgeType(item.documentStatus || 'PENDING')} style={styles.smallBadge}/>
          </View>
        </View>

        <AppButton
          title="Add Verified Doc on Behalf"
          variant="secondary"
          compact
          onPress={() => setDocModalResident(item)}
          style={styles.cardFooterBtn}
        />
      </AppCard>
    </Animated.View>);

    return (<SafeAreaView style={styles.safeArea} edges={['top']}>
      <AppHeader title={localizedUiText.m_70761c1912c0} showBack onBack={navigation.goBack}/>
      
      <WarningBanner message={localizedUiText.m_e07e2f70efae}/>

      <View style={styles.controls}>
        <View style={styles.actionToolbar}>
          <AppButton
            title="+ Generate Member User"
            variant="primary"
            compact
            onPress={() => setCreateModalVisible(true)}
          />
          <AppButton
            title="Sync Checks"
            variant="secondary"
            compact
            onPress={() => { void refetch(); void loadVerificationQueue(); }}
          />
        </View>
        <SearchBar value={search} onChangeText={setSearch} placeholder={localizedUiText.m_28093dd4406b}/>
        <FilterChips options={roles.map(r => ({ label: r, value: r }))} selected={selectedRole} onChange={setSelectedRole}/>

        {verificationDocs.length > 0 && (
          <View style={styles.verificationSection}>
            <Text style={styles.sectionTitle}>Background Document Verification Flags ({verificationDocs.length})</Text>
            {verificationDocs.map((doc) => {
              const vStatus = String(doc.verificationStatus ?? 'PENDING_VERIFICATION');
              const vFlag = String(doc.verificationFlag ?? 'BACKGROUND_CHECK_PENDING');
              const docId = String(doc.id ?? '');
              return (
                <AppCard key={docId} style={styles.card}>
                  <View style={styles.headerRow}>
                    <Text style={styles.detailVal}>{String(doc.title ?? 'Document')}</Text>
                    <StatusBadge label={vStatus.replaceAll('_', ' ')} type={getKycBadgeType(vStatus)} />
                  </View>
                  <Text style={styles.detailLbl}>Flag: {vFlag} · {Boolean(doc.uploadedOnBehalf) ? 'Uploaded on behalf' : 'Resident upload'}</Text>
                  {vStatus !== 'VERIFIED' && (
                    <AppButton title="Run Verification Check Now" variant="secondary" compact onPress={() => void handleRunVerificationNow(docId)} style={styles.cardFooterBtn} />
                  )}
                </AppCard>
              );
            })}
          </View>
        )}
      </View>

      {isLoading ? (<View style={styles.centered}>
          <ActivityIndicator size="large" color={Colors.primary}/>
        </View>) : error ? (<EmptyState title={localizedUiText.m_a491ddff9c85} description={error.message} iconName="alert-circle-outline"/>) : filtered.length === 0 ? (<EmptyState title={localizedUiText.m_3071b9d52508} description={localizedUiText.m_d8c32a443970} iconName="people-outline"/>) : (<FlatList data={filtered} renderItem={renderResidentItem} keyExtractor={item => item.id} contentContainerStyle={styles.list} showsVerticalScrollIndicator={false}/>)}

      <Modal visible={createModalVisible} transparent animationType="fade" onRequestClose={() => setCreateModalVisible(false)}>
        <View style={styles.modalOverlay}>
          <View style={styles.modalCard}>
            <ScrollView showsVerticalScrollIndicator={false}>
              <Text style={styles.modalTitle}>Generate Member Account</Text>
              <Text style={styles.modalSubtitle}>Creates an active society user ready for OTP login.</Text>
              <FormField label="Full Name *" value={newMember.fullName} onChangeText={(v) => setNewMember((p) => ({ ...p, fullName: v }))} placeholder="e.g. Rohan Kulkarni" />
              <FormField label="Mobile Number *" value={newMember.mobileNumber} onChangeText={(v) => setNewMember((p) => ({ ...p, mobileNumber: v }))} placeholder="10-digit mobile" />
              <FormField label="Email (optional)" value={newMember.email} onChangeText={(v) => setNewMember((p) => ({ ...p, email: v }))} placeholder="member@society.in" />
              <FormField label="Flat / Unit Number" value={newMember.unitNumber} onChangeText={(v) => setNewMember((p) => ({ ...p, unitNumber: v }))} placeholder="e.g. A-101" />
              <FilterChips options={MEMBER_ROLE_CHIPS} selected={newMember.role} onChange={(val) => setNewMember((p) => ({ ...p, role: val }))} />
              <View style={styles.modalActions}>
                <AppButton title="Cancel" variant="secondary" compact onPress={() => setCreateModalVisible(false)} />
                <AppButton title="Generate User" variant="primary" compact loading={submitting} onPress={() => void handleCreateResident()} />
              </View>
            </ScrollView>
          </View>
        </View>
      </Modal>

      <Modal visible={!!docModalResident} transparent animationType="fade" onRequestClose={() => setDocModalResident(null)}>
        <View style={styles.modalOverlay}>
          <View style={styles.modalCard}>
            <ScrollView showsVerticalScrollIndicator={false}>
              <Text style={styles.modalTitle}>Upload Document on Behalf</Text>
              <Text style={styles.modalSubtitle}>Member: {docModalResident?.name} ({docModalResident?.unitNumber}) — multi-layer encrypted & verified in background.</Text>
              <FormField label="Document Title *" value={docForm.title} onChangeText={(v) => setDocForm((p) => ({ ...p, title: v }))} />
              <FilterChips options={DOC_CATEGORY_CHIPS} selected={docForm.category} onChange={(val) => setDocForm((p) => ({ ...p, category: val }))} />
              <FormField label="File Name *" value={docForm.fileName} onChangeText={(v) => setDocForm((p) => ({ ...p, fileName: v }))} />
              <FormField label="Document Verification Note / Text" value={docForm.contentText} onChangeText={(v) => setDocForm((p) => ({ ...p, contentText: v }))} />
              <View style={styles.modalActions}>
                <AppButton title="Cancel" variant="secondary" compact onPress={() => setDocModalResident(null)} />
                <AppButton title="Encrypt & Upload" variant="primary" compact loading={submitting} onPress={() => void handleUploadMemberDocument()} />
              </View>
            </ScrollView>
          </View>
        </View>
      </Modal>
    </SafeAreaView>);
}
