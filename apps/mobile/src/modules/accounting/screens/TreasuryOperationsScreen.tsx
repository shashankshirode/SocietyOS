import React, { useEffect, useState, useCallback } from "react";
import { ScrollView, Text, View, TextInput, Pressable } from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";
import { AppHeader } from "../../../shared/components/AppHeader";
import { AppCard } from "../../../shared/cards/AppCard";
import { AppButton } from "../../../shared/components/AppButton";
import { StatusBadge } from "../../../shared/components/StatusBadge";
import { AppAlert } from "../../../ui/modal/AppAlert";
import { apiClient } from "../../../core/api/apiClient";
import { useMessages } from "../../../messages/useMessages";
import type { NavigationOnlyScreenProps } from "../../../app/navigation/navigation.types";
import { styles } from "../styles/screens/TreasuryOperationsScreen.styles";

type LedgerTxItem = {
  id: string;
  entry_number: string;
  description: string;
  total_debit: number;
  total_credit: number;
  status: string;
};

type BankTxnItem = {
  id: string;
  description: string;
  reference_number: string | null;
  txn_type: string;
  amount: number;
  match_status: string;
};

type BankStmtItem = {
  id: string;
  bank_name: string;
  account_number_masked: string;
  status: string;
  transactions: BankTxnItem[];
};

type ClosePeriodItem = {
  id: string;
  period_label: string;
  status: string;
  total_debits: number;
  total_credits: number;
  unreconciled_bank_count: number;
};

type TaxReturnItem = {
  id: string;
  tax_type: string;
  period_label: string;
  section_or_return: string;
  tax_amount: number;
  status: string;
};

export function TreasuryOperationsScreen({ navigation }: NavigationOnlyScreenProps) {
  const messages = useMessages();
  const [activeTab, setActiveTab] = useState<"LEDGER" | "RECON" | "TAX_CLOSE">("LEDGER");
  const [ledgerTxs, setLedgerTxs] = useState<LedgerTxItem[]>([]);
  const [bankStatements, setBankStatements] = useState<BankStmtItem[]>([]);
  const [closePeriods, setClosePeriods] = useState<ClosePeriodItem[]>([]);
  const [taxReturns, setTaxReturns] = useState<TaxReturnItem[]>([]);
  const [journalDesc, setJournalDesc] = useState("");
  const [journalAmount, setJournalAmount] = useState("1500");
  const [busy, setBusy] = useState(false);

  const loadAll = useCallback(async () => {
    try {
      const [gl, stmts, closes, taxes] = await Promise.all([
        apiClient.get<{ transactions?: LedgerTxItem[] }>("/accounting/ledger"),
        apiClient.get<BankStmtItem[]>("/accounting/bank-statements"),
        apiClient.get<ClosePeriodItem[]>("/accounting/month-end-close"),
        apiClient.get<TaxReturnItem[]>("/accounting/tax/returns"),
      ]);
      setLedgerTxs(gl.transactions ?? []);
      setBankStatements(stmts ?? []);
      setClosePeriods(closes ?? []);
      setTaxReturns(taxes ?? []);
    } catch {
      return;
    }
  }, []);

  useEffect(() => {
    let mounted = true;
    Promise.all([
      apiClient.get<{ transactions?: LedgerTxItem[] }>("/accounting/ledger"),
      apiClient.get<BankStmtItem[]>("/accounting/bank-statements"),
      apiClient.get<ClosePeriodItem[]>("/accounting/month-end-close"),
      apiClient.get<TaxReturnItem[]>("/accounting/tax/returns"),
    ]).then(([gl, stmts, closes, taxes]) => {
      if (!mounted) return;
      setLedgerTxs(gl.transactions ?? []);
      setBankStatements(stmts ?? []);
      setClosePeriods(closes ?? []);
      setTaxReturns(taxes ?? []);
    }).catch(() => {
      return;
    });
    return () => {
      mounted = false;
    };
  }, []);

  const handlePostJournal = async () => {
    const amount = Number(journalAmount);
    if (!journalDesc.trim() || Number.isNaN(amount) || amount <= 0) {
      AppAlert.alert(String(messages.uiLiterals.m_54a0e8c17ebb), String(messages.uiLiterals.m_7c41935e443c));
      return;
    }
    setBusy(true);
    try {
      await apiClient.post("/accounting/ledger", {
        description: journalDesc.trim(),
        lines: [
          { accountCode: "1020", debit: amount, credit: 0, narration: journalDesc.trim() },
          { accountCode: "2010", debit: 0, credit: amount, narration: journalDesc.trim() },
        ],
      });
      setJournalDesc("");
      await loadAll();
    } catch (err) {
      AppAlert.alert(String(messages.uiLiterals.m_54a0e8c17ebb), err instanceof Error ? err.message : "Failed");
    } finally {
      setBusy(false);
    }
  };

  const handleReverseTx = async (txId: string) => {
    setBusy(true);
    try {
      await apiClient.post(`/accounting/ledger/${txId}/reverse`, { reason: "Treasurer ledger reversal" });
      await loadAll();
    } catch (err) {
      AppAlert.alert(String(messages.uiLiterals.m_54a0e8c17ebb), err instanceof Error ? err.message : "Failed");
    } finally {
      setBusy(false);
    }
  };

  const handleImportBankAndMatch = async () => {
    setBusy(true);
    try {
      await apiClient.post("/accounting/bank-statements", {
        bankName: "HDFC Society Current Account",
        accountNumberMasked: "XXXXXX4821",
        openingBalance: 1425000,
        closingBalance: 1589400,
        transactions: [
          {
            description: "UPI MAINTENANCE A-101 SETTLEMENT",
            referenceNumber: "B-202-NOV",
            txnType: "CREDIT",
            amount: 4500,
          },
        ],
      });
      await loadAll();
    } catch (err) {
      AppAlert.alert(String(messages.uiLiterals.m_54a0e8c17ebb), err instanceof Error ? err.message : "Failed");
    } finally {
      setBusy(false);
    }
  };

  const handleGenerateGst = async () => {
    setBusy(true);
    try {
      await apiClient.post("/accounting/tax/returns/generate", { taxType: "GST", periodLabel: "Nov 2026" });
      await loadAll();
    } catch (err) {
      AppAlert.alert(String(messages.uiLiterals.m_54a0e8c17ebb), err instanceof Error ? err.message : "Failed");
    } finally {
      setBusy(false);
    }
  };

  const handleClosePeriod = async (closeId: string) => {
    setBusy(true);
    try {
      await apiClient.post(`/accounting/month-end-close/${closeId}/close`, {});
      await loadAll();
    } catch (err) {
      AppAlert.alert(String(messages.uiLiterals.m_54a0e8c17ebb), err instanceof Error ? err.message : "Failed");
    } finally {
      setBusy(false);
    }
  };

  return (
    <SafeAreaView style={styles.safeArea} edges={["top"]}>
      <AppHeader title={messages.treasuryOps.screenTitle} showBack onBack={() => navigation.goBack()} />
      <ScrollView contentContainerStyle={styles.scroll}>
        <View style={styles.tabRow}>
          <Pressable style={[styles.tabButton, activeTab === "LEDGER" && styles.tabButtonActive]} onPress={() => setActiveTab("LEDGER")}>
            <Text style={[styles.tabText, activeTab === "LEDGER" && styles.tabTextActive]}>{messages.treasuryOps.tabLedger}</Text>
          </Pressable>
          <Pressable style={[styles.tabButton, activeTab === "RECON" && styles.tabButtonActive]} onPress={() => setActiveTab("RECON")}>
            <Text style={[styles.tabText, activeTab === "RECON" && styles.tabTextActive]}>{messages.treasuryOps.tabRecon}</Text>
          </Pressable>
          <Pressable style={[styles.tabButton, activeTab === "TAX_CLOSE" && styles.tabButtonActive]} onPress={() => setActiveTab("TAX_CLOSE")}>
            <Text style={[styles.tabText, activeTab === "TAX_CLOSE" && styles.tabTextActive]}>{messages.treasuryOps.tabTaxClose}</Text>
          </Pressable>
        </View>

        {activeTab === "LEDGER" ? (
          <View>
            <AppCard style={styles.card}>
              <Text style={styles.cardTitle}>{messages.treasuryOps.postJournalButton}</Text>
              <TextInput
                style={styles.input}
                value={journalDesc}
                onChangeText={setJournalDesc}
                placeholder={String(messages.uiLiterals.m_3a7ee5724404)}
              />
              <TextInput
                style={styles.input}
                value={journalAmount}
                onChangeText={setJournalAmount}
                keyboardType="numeric"
              />
              <AppButton title={messages.treasuryOps.postJournalButton} onPress={handlePostJournal} loading={busy} variant="primary" />
            </AppCard>
            {ledgerTxs.map((tx) => (
              <AppCard key={tx.id} style={styles.card}>
                <View style={styles.rowBetween}>
                  <Text style={styles.cardTitle}>{tx.entry_number}</Text>
                  <StatusBadge label={tx.status} type={tx.status === "POSTED" ? "success" : "warning"} />
                </View>
                <Text style={styles.cardMeta}>{tx.description}</Text>
                <Text style={styles.cardMeta}>Dr: {tx.total_debit} | Cr: {tx.total_credit}</Text>
                {tx.status === "POSTED" ? (
                  <AppButton title={messages.treasuryOps.reverseButton} onPress={() => handleReverseTx(tx.id)} variant="secondary" compact style={styles.actionButton} />
                ) : null}
              </AppCard>
            ))}
          </View>
        ) : null}

        {activeTab === "RECON" ? (
          <View>
            <AppButton title={messages.treasuryOps.importBankButton} onPress={handleImportBankAndMatch} loading={busy} variant="primary" style={styles.card} />
            {bankStatements.map((stmt) => (
              <AppCard key={stmt.id} style={styles.card}>
                <Text style={styles.cardTitle}>{stmt.bank_name} ({stmt.account_number_masked})</Text>
                {(stmt.transactions ?? []).map((t) => (
                  <View key={t.id} style={styles.rowBetween}>
                    <Text style={styles.cardMeta}>{t.description} ({t.amount})</Text>
                    <StatusBadge label={t.match_status} type={t.match_status === "UNMATCHED" ? "warning" : "success"} />
                  </View>
                ))}
              </AppCard>
            ))}
          </View>
        ) : null}

        {activeTab === "TAX_CLOSE" ? (
          <View>
            <AppButton title={messages.treasuryOps.generateGstButton} onPress={handleGenerateGst} loading={busy} variant="primary" style={styles.card} />
            {taxReturns.map((tr) => (
              <AppCard key={tr.id} style={styles.card}>
                <View style={styles.rowBetween}>
                  <Text style={styles.cardTitle}>{tr.tax_type} - {tr.section_or_return}</Text>
                  <StatusBadge label={tr.status} type="success" />
                </View>
                <Text style={styles.cardMeta}>{tr.period_label} | {tr.tax_amount}</Text>
              </AppCard>
            ))}
            {closePeriods.map((cp) => (
              <AppCard key={cp.id} style={styles.card}>
                <View style={styles.rowBetween}>
                  <Text style={styles.cardTitle}>{cp.period_label}</Text>
                  <StatusBadge label={cp.status} type={cp.status === "CLOSED" ? "success" : "warning"} />
                </View>
                <Text style={styles.cardMeta}>Dr {cp.total_debits} / Cr {cp.total_credits}</Text>
                {cp.status !== "CLOSED" ? (
                  <AppButton title={messages.treasuryOps.closePeriodButton} onPress={() => handleClosePeriod(cp.id)} variant="primary" compact style={styles.actionButton} />
                ) : null}
              </AppCard>
            ))}
          </View>
        ) : null}
      </ScrollView>
    </SafeAreaView>
  );
}
