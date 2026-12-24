import React, { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  PermissionsAndroid,
  RefreshControl,
  ScrollView,
  Switch,
  View,
} from 'react-native';
import { CheckCheck, Clock3, ScanLine } from 'lucide-react-native';
import NativeLedger from '../specs/NativeLedger';
import { get, save } from './api';
import { dateLabel, eligible, money, type Account, type Draft } from './model';
import { useWorkspace } from './navigation';
import { content } from './overview';
import { usePickers } from './pickers';
import {
  Button,
  c,
  card,
  Chip,
  ErrorBox,
  errorMessage,
  Heading,
  Loading,
  row,
  SelectField,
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
  const nav = useWorkspace();
  const { chooseOption } = usePickers();
  const [showMappings, setShowMappings] = useState(false);
  const [data, setData] = useState<Contents>();
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [error, setError] = useState('');
  const [live, setLive] = useState(false);
  const [waiting, setWaiting] = useState(0);
  const [refreshing, setRefreshing] = useState(false);
  const [notice, setNotice] = useState('');
  const refresh = useCallback(async () => {
    try {
      const phone = await NativeLedger.inboxState();
      setLive(
        phone.live &&
          (await PermissionsAndroid.check(
            PermissionsAndroid.PERMISSIONS.RECEIVE_SMS,
          )),
      );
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
  const processing = waiting > 0 || data?.drafts.some(d => !d.amountInPaisa);
  useEffect(() => {
    if (!processing) return;
    const timer = setTimeout(refresh, error ? 15000 : 4000);
    return () => clearTimeout(timer);
  }, [processing, data, refresh, error]);
  async function toggle(enabled: boolean) {
    try {
      if (enabled) {
        const result = await PermissionsAndroid.request(
          PermissionsAndroid.PERMISSIONS.RECEIVE_SMS,
        );
        if (result !== PermissionsAndroid.RESULTS.GRANTED) {
          Alert.alert(
            'SMS access is off',
            'Allow SMS in Android settings for live detection. Sharing still works.',
          );
          return;
        }
      }
      await NativeLedger.enableSms(enabled);
      setLive(enabled);
    } catch (e) {
      setError(errorMessage(e));
    }
  }
  async function change(path: string, body?: unknown) {
    try {
      await save(path, body);
      await refresh();
    } catch (e) {
      setError(errorMessage(e));
    }
  }
  function mappingCard(mapping: Mapping) {
    const choices = eligible(accounts, mapping.kind === 'SOURCE');
    const path = '/mappings/' + mapping.id;
    return (
      <View key={mapping.id} style={[card, { gap: 12 }]}>
        <T bold>{mapping.label}</T>
        <SelectField
          label={mapping.kind === 'SOURCE' ? 'Credit account' : 'Debit account'}
          value={
            choices.find(a => a.id === mapping.accountId)?.name ||
            'Choose an account'
          }
          onPress={() =>
            chooseOption(
              'Change mapping',
              choices.map(a => ({ id: a.id, label: a.name })),
              accountId => change(path, { accountId }),
              mapping.accountId,
              true,
            )
          }
        />
        <Button
          tone="light"
          label="Forget"
          onPress={() =>
            confirm('Forget this mapping?', 'Forget', () =>
              change(path, { accountId: null }),
            )
          }
        />
      </View>
    );
  }
  function draftCard(draft: Draft) {
    const path = '/inbox/' + draft.id;
    return (
      <View key={draft.id} style={[card, { gap: 14 }]}>
        <View style={row}>
          {draft.amountInPaisa ? (
            <ScanLine color={c.teal} size={22} />
          ) : (
            <Clock3 color={c.muted} size={22} />
          )}
          <View style={{ flex: 1, gap: 4 }}>
            <T bold size={17}>
              {draft.merchant || 'Bank alert'}
            </T>
            <T color={c.muted} size={13}>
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
          <T color={c.red}>Possible duplicate · same date and amount</T>
        )}
        {!draft.amountInPaisa && (
          <T color={c.muted}>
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
            {draft.amountInPaisa ? (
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
      <Heading title="Expense inbox" />
      <View style={[card, row]}>
        <View style={{ flex: 1, gap: 5 }}>
          <T bold>Live SMS detection</T>
          <T size={13} color={c.muted}>
            Send new spending alerts to your backend for AI review. Sharing
            works with this off.
          </T>
        </View>
        <Switch
          accessibilityLabel="Live SMS detection"
          value={live}
          onValueChange={toggle}
          trackColor={{ true: c.teal }}
        />
      </View>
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
        <T color={c.teal}>{waiting} on device · will sync automatically</T>
      )}
      {!!notice && <T color={c.teal}>{notice}</T>}
      {!!error && <ErrorBox text={error} retry={refresh} />}
      {!data && !error && <Loading />}
      {data &&
        (showMappings
          ? data.mappings.map(mappingCard)
          : data.drafts.map(draftCard))}
      {data &&
        !waiting &&
        !(showMappings ? data.mappings : data.drafts).length && (
          <View
            style={[
              card,
              { alignItems: 'center', gap: 10, paddingVertical: 28 },
            ]}
          >
            <CheckCheck color={c.teal} size={28} />
            <T bold size={17}>
              {showMappings ? 'No saved mappings' : 'All caught up'}
            </T>
            <T color={c.muted} style={{ textAlign: 'center' }}>
              {showMappings
                ? 'Choose Remember when approving an expense to reuse your account selections.'
                : 'Share a bank SMS to AccountPal to try it. Only approved expenses enter your ledger.'}
            </T>
          </View>
        )}
    </ScrollView>
  );
}
