import { useTheme } from './theme';
import React, { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  View,
} from 'react-native';
import {
  BrainCircuit,
  CheckCheck,
  ChevronDown,
  Clock3,
  ScanLine,
} from 'lucide-react-native';
import NativeLedger from '../specs/NativeLedger';
import { get, save } from './api';
import { dateLabel, eligible, money, type Account, type Draft } from './model';
import { useWorkspace } from './navigation';
import { usePickers } from './pickers';
import {
  AccountTabs,
  Button,
  content,
  Chip,
  ErrorBox,
  errorMessage,
  Heading,
  Loading,
  row,
  T,
} from './ui';

type Mapping = {
  id: string;
  kind: 'SOURCE' | 'MERCHANT';
  label: string;
  accountId: string;
};
type Contents = { drafts: Draft[]; mappings: Mapping[] };

function confirm(title: string, label: string, action: () => void) {
  Alert.alert(title, 'Your ledger will stay unchanged.', [
    { text: 'Cancel', style: 'cancel' },
    { text: label, style: 'destructive', onPress: action },
  ]);
}

export function Inbox() {
  const { colors, card } = useTheme();
  const nav = useWorkspace();
  const { chooseOption } = usePickers();
  const [showMappings, setShowMappings] = useState(false);
  const [mappingTab, setMappingTab] = useState('Debit');
  const [data, setData] = useState<Contents>();
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [error, setError] = useState('');
  const [waiting, setWaiting] = useState(0);
  const [refreshing, setRefreshing] = useState(false);
  const [notice, setNotice] = useState('');
  const refresh = useCallback(async () => {
    try {
      const phone = await NativeLedger.inboxState();
      setWaiting(phone.waiting);
      if (phone.notice) setNotice(phone.notice);
      setData(await get<Contents>('/inbox'));
      setError('');
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setRefreshing(false);
    }
  }, []);
  useEffect(() => {
    refresh();
    get<Account[]>('/accounts')
      .then(setAccounts)
      .catch(e => setError(errorMessage(e)));
  }, [refresh, nav.revision]);
  const processing = waiting > 0 || data?.drafts.some(d => !readyForReview(d));
  useEffect(() => {
    if (!processing) return;
    const timer = setTimeout(refresh, error ? 15000 : 4000);
    return () => clearTimeout(timer);
  }, [processing, data, refresh, error]);
  async function change(path: string, body?: unknown) {
    try {
      await save(path, body);
      await refresh();
    } catch (e) {
      setError(errorMessage(e));
    }
  }
  function mappingRow(mapping: Mapping, index: number) {
    const choices = eligible(accounts, mapping.kind === 'SOURCE');
    const accountName =
      choices.find(account => account.id === mapping.accountId)?.name ||
      'Choose an account';
    const path = '/mappings/' + mapping.id;

    function chooseAccount() {
      chooseOption(
        'Change mapping',
        choices.map(account => ({ id: account.id, label: account.name })),
        accountId => change(path, { accountId }),
        mapping.accountId,
        true,
      );
    }

    function forget() {
      confirm('Forget this mapping?', 'Forget', () =>
        change(path, { accountId: null }),
      );
    }

    return (
      <View
        key={mapping.id}
        style={[row, index > 0 && styles.divider, { borderColor: colors.line }]}
      >
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={
            'Change mapping for ' + mapping.label + ', ' + accountName
          }
          onPress={chooseAccount}
          style={styles.mapping}
          android_ripple={{ color: colors.pale }}
        >
          <T bold>{mapping.label}</T>
          <View style={styles.account}>
            <T size={14} color={colors.teal} style={styles.accountName}>
              {accountName}
            </T>
            <ChevronDown size={15} color={colors.teal} />
          </View>
        </Pressable>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={'Forget mapping for ' + mapping.label}
          onPress={forget}
          style={styles.forget}
          android_ripple={{ color: colors.errorSurface }}
        >
          <T size={13} color={colors.red}>
            Forget
          </T>
        </Pressable>
      </View>
    );
  }

  function mappingList(mappings: Mapping[]) {
    const debit = mappings.filter(mapping => mapping.kind === 'MERCHANT');
    const credit = mappings.filter(mapping => mapping.kind === 'SOURCE');
    const visible = mappingTab === 'Debit' ? debit : credit;
    return (
      <>
        <AccountTabs
          tabs={[
            { label: 'Debit', count: debit.length },
            { label: 'Credit', count: credit.length },
          ]}
          selected={mappingTab}
          onSelect={setMappingTab}
        />
        {visible.length > 0 && (
          <View style={[card, styles.mappings]}>{visible.map(mappingRow)}</View>
        )}
        {mappings.length > 0 && !visible.length && (
          <T size={14} color={colors.muted}>
            {'No ' + mappingTab.toLowerCase() + ' mappings'}
          </T>
        )}
      </>
    );
  }

  function readyForReview(draft: Draft) {
    return draft.readyForReview ?? !!draft.amountInPaisa;
  }
  function draftCard(draft: Draft) {
    const ready = readyForReview(draft);
    const path = '/inbox/' + draft.id;
    return (
      <View key={draft.id} style={[card, { gap: 14 }]}>
        <View style={row}>
          {ready ? (
            <ScanLine color={colors.teal} size={22} />
          ) : (
            <Clock3 color={colors.muted} size={22} />
          )}
          <View style={{ flex: 1, gap: 4 }}>
            <T bold size={17}>
              {draft.merchant || 'Bank alert'}
            </T>
            <T color={colors.muted} size={13}>
              {[draft.source, dateLabel(draft.date)]
                .filter(Boolean)
                .join(' · ')}
            </T>
          </View>
          {draft.amountInPaisa && (
            <T bold size={18}>
              {money(draft.amountInPaisa)}
            </T>
          )}
        </View>
        {draft.duplicate && (
          <T color={colors.red}>Possible duplicate · same date and amount</T>
        )}
        {ready && !draft.amountInPaisa && (
          <T color={colors.muted}>Enter the amount during review.</T>
        )}
        {!ready && (
          <T color={colors.muted}>
            {draft.retrying
              ? 'Waiting for AI · retries automatically'
              : 'Queued for extraction…'}
          </T>
        )}
        <View style={row}>
          <Button
            label="Ignore"
            tone="light"
            onPress={() =>
              confirm('Ignore this alert?', 'Ignore', () =>
                change(path + '/ignore'),
              )
            }
          />
          <View style={{ flex: 1 }}>
            {ready ? (
              <Button
                label="Review"
                tone="green"
                onPress={() => nav.open({ kind: 'entry', draft })}
              />
            ) : (
              draft.retrying && (
                <Button label="Retry" onPress={() => change(path + '/retry')} />
              )
            )}
          </View>
        </View>
      </View>
    );
  }
  return (
    <ScrollView
      contentContainerStyle={content}
      refreshControl={
        <RefreshControl
          refreshing={refreshing}
          onRefresh={() => {
            setRefreshing(true);
            refresh();
          }}
        />
      }
    >
      <Heading
        title="Expense inbox"
        action={
          <Button
            label="AI learning"
            icon={BrainCircuit}
            tone="light"
            onPress={() => nav.open({ kind: 'learning' })}
          />
        }
      />
      <View style={row}>
        <Chip
          text={
            'Pending' + (data?.drafts.length ? ' · ' + data.drafts.length : '')
          }
          active={!showMappings}
          onPress={() => setShowMappings(false)}
        />
        <Chip
          text="Mappings"
          active={showMappings}
          onPress={() => setShowMappings(true)}
        />
      </View>
      {waiting > 0 && (
        <T color={colors.teal}>{waiting} on device · will sync automatically</T>
      )}
      {!!notice && <T color={colors.teal}>{notice}</T>}
      {!!error && <ErrorBox text={error} retry={refresh} />}
      {!data && !error && <Loading />}
      {data &&
        (showMappings
          ? mappingList(data.mappings)
          : data.drafts.map(draftCard))}
      {data &&
        (showMappings
          ? !data.mappings.length
          : !waiting && !data.drafts.length) && (
          <View
            style={[
              card,
              { alignItems: 'center', gap: 10, paddingVertical: 28 },
            ]}
          >
            <CheckCheck color={colors.teal} size={28} />
            <T bold size={17}>
              {showMappings ? 'No saved mappings' : 'All caught up'}
            </T>
            <T color={colors.muted} style={{ textAlign: 'center' }}>
              {showMappings
                ? 'Choose Remember when approving an expense to reuse your account selections.'
                : 'Share an expense SMS with AccountPal. It syncs when you’re online and waits here for your approval.'}
            </T>
          </View>
        )}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  mappings: { padding: 0, overflow: 'hidden' },
  divider: { borderTopWidth: StyleSheet.hairlineWidth },
  mapping: {
    flex: 1,
    paddingLeft: 14,
    paddingVertical: 9,
    gap: 2,
    minHeight: 48,
  },
  account: { ...row, gap: 4 },
  accountName: { flexShrink: 1 },
  forget: { minHeight: 48, justifyContent: 'center', paddingHorizontal: 14 },
});
