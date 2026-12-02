import { RefreshControl, ScrollView, Text, View } from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";
import { AppHeader } from "../../../shared/components/AppHeader";
import { AppCard } from "../../../shared/cards/AppCard";
import { AppButton } from "../../../shared/components/AppButton";
import { useFeatureFlags } from "../../../core/featureFlags/featureFlags";
import type { FeatureEntitlementItem } from "../../../core/featureFlags/societyEntitlementsStore";
import { useAuthSession } from "../../../core/auth/useAuthSession";
import { styles } from "../styles/screens/FeatureConfigurationScreen.styles";

export function FeatureConfigurationScreen({ navigation }: {
    navigation: {
        navigate: (route: string, params?: JsonObject) => void;
        goBack: () => void;
    };
}) {
    const { session } = useAuthSession();
    const {
        planCode,
        societyName,
        enabledFeatures,
        missingFeatures,
        isLoading,
        error,
        refetch,
    } = useFeatureFlags();

    const activeSocietyLabel = societyName || session?.societyName || "Your Society";

    const renderFeatureCard = (item: FeatureEntitlementItem, included: boolean) => (
        <AppCard style={included ? styles.card : styles.cardMissing} key={item.flagKey}>
            <View style={styles.row}>
                <View style={styles.textContainer}>
                    <Text style={styles.flagLabel}>{item.title}</Text>
                    <Text style={styles.flagDesc}>{item.description}</Text>
                    {!included && (
                        <Text style={styles.tierHint}>
                            Available on {item.minimumTier}+ plan
                        </Text>
                    )}
                </View>
                <View style={included ? styles.includedBadge : styles.missingBadge}>
                    <Text style={included ? styles.includedBadgeText : styles.missingBadgeText}>
                        {included ? "INCLUDED" : "MISSING"}
                    </Text>
                </View>
            </View>
        </AppCard>
    );

    return (
        <SafeAreaView style={styles.safeArea} edges={["top"]}>
            <AppHeader title="Society Plan & Features" showBack onBack={navigation.goBack} />

            <ScrollView
                contentContainerStyle={styles.scrollContent}
                showsVerticalScrollIndicator={false}
                refreshControl={
                    <RefreshControl refreshing={isLoading} onRefresh={() => void refetch()} />
                }
            >
                <AppCard style={styles.summaryCard}>
                    <View style={styles.summaryTopRow}>
                        <Text style={styles.societyTitle}>{activeSocietyLabel}</Text>
                        <View style={styles.planBadge}>
                            <Text style={styles.planBadgeText}>{planCode}</Text>
                        </View>
                    </View>
                    <Text style={styles.summarySubtitle}>
                        Features shown below are provisioned for your society by the SocietyOS Product Owner.
                    </Text>

                    <View style={styles.statsRow}>
                        <View style={styles.statPillIncluded}>
                            <Text style={styles.statCount}>{enabledFeatures.length}</Text>
                            <Text style={styles.statLabel}>Features Included</Text>
                        </View>
                        <View style={styles.statPillMissing}>
                            <Text style={styles.statCount}>{missingFeatures.length}</Text>
                            <Text style={styles.statLabel}>Features Missing</Text>
                        </View>
                    </View>

                    {error && (
                        <Text style={styles.tierHint}>Sync warning: {error}</Text>
                    )}

                    <AppButton
                        title="Sync Latest Plan Entitlements"
                        variant="secondary"
                        onPress={() => void refetch()}
                        loading={isLoading}
                        style={styles.saveBtn}
                    />
                </AppCard>

                <Text style={styles.sectionHeader}>
                    WHAT YOU ARE GETTING ({enabledFeatures.length})
                </Text>
                {enabledFeatures.map((item) => renderFeatureCard(item, true))}

                <Text style={styles.sectionHeader}>
                    WHAT YOU ARE MISSING ({missingFeatures.length})
                </Text>
                {missingFeatures.length === 0 ? (
                    <AppCard style={styles.card}>
                        <Text style={styles.flagLabel}>All Platform Features Unlocked</Text>
                        <Text style={styles.flagDesc}>
                            Your society has access to every SocietyOS module in the catalog.
                        </Text>
                    </AppCard>
                ) : (
                    missingFeatures.map((item) => renderFeatureCard(item, false))
                )}

                <Text style={styles.governanceNote}>
                    Need additional modules unlocked for {activeSocietyLabel}? Contact your SocietyOS Product Owner to upgrade from {planCode}.
                </Text>
            </ScrollView>
        </SafeAreaView>
    );
}
