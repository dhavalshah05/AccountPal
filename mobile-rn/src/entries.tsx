import { useTheme } from './theme';
import { usePickers } from './pickers';
import React, { useState } from 'react';
import { Alert, Linking, Pressable, StyleSheet, View } from 'react-native';
import NativeLedger from '../specs/NativeLedger';
import { DatedList, entryCount } from './DatedList';
import {
  CalendarDays,
  MoreHorizontal,
  Plus,
  Undo2,
  X,
} from 'lucide-react-native';
import { get, save } from './api';
import {
  dateLabel,
  decimal,
  money,
  query,
  rangeLabel,
  type Entry,
  type Range,
} from './model';
import { useWorkspace } from './navigation';
import {
  Blank,
  Button,
  ErrorBox,
  errorMessage,
  IconButton,
  Loading,
  row,
  T,
  useData,
} from './ui';

function explainSplitwiseAccess() {
  Alert.alert(
    'Allow Splitwise autofill?',
    'When you tap Share to Splitwise, AccountPal uses Android Accessibility to read the blank Splitwise form, select INR and the entry date, and fill the amount and description. This happens on your phone. You choose who to split with and tap Save in Splitwise.\n\nEnable Splitwise autofill under Installed apps or Downloaded apps, then return here and share again.',
    [
      { text: 'Cancel', style: 'cancel' },
      {
        text: 'Open settings',
        onPress: () =>
          Linking.sendIntent('android.settings.ACCESSIBILITY_SETTINGS').catch(
            () => Alert.alert('Open Settings → Accessibility on your phone.'),
          ),
      },
    ],
  );
}

async function shareToSplitwise(entry: Entry) {
  try {
    const opened = await NativeLedger.shareToSplitwise(
      entry.description,
      decimal(entry.amountInPaisa),
      entry.date,
    );
    if (!opened) explainSplitwiseAccess();
  } catch (error) {
    Alert.alert('Could not open Splitwise', errorMessage(error));
  }
}

export function Entries() {
  const { colors, card } = useTheme();
  const { chooseOption, chooseRange } = usePickers();
  const nav = useWorkspace();
  const [range, setRange] = useState<Range>({});
  const [deleted, setDeleted] = useState<{
    id: string;
    deletedAt: string;
  } | null>(null);
  const [busy, setBusy] = useState(false),
    [error, setError] = useState('');
  const path = query('/transactions', range);
  const result = useData(() => get<Entry[]>(path), path + nav.revision);
  async function remove(entry: Entry) {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      const deletion = await save<{ deletedAt: string }>(
        '/transactions/' + entry.id + '/delete',
        entry,
      );
      setDeleted({ id: entry.id, deletedAt: deletion.deletedAt });
      nav.refresh();
    } catch (e) {
      setError(errorMessage(e));
      nav.refresh();
    } finally {
      setBusy(false);
    }
  }
  function confirm(entry: Entry) {
    Alert.alert(
      'Delete this entry?',
      money(entry.amountInPaisa) +
        ' · ' +
        dateLabel(entry.date) +
        '\nThis removes the entry from both account ledgers.',
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Delete entry',
          style: 'destructive',
          onPress: () => remove(entry),
        },
      ],
      { cancelable: true },
    );
  }
  function showActions(entry: Entry) {
    if (busy) return;
    chooseOption(
      'Entry actions',
      [
        { id: 'edit', label: 'Edit entry' },
        { id: 'splitwise', label: 'Share to Splitwise' },
        { id: 'delete', label: 'Delete entry' },
      ],
      id => {
        switch (id) {
          case 'edit':
            return nav.open({ kind: 'entry', entry });
          case 'splitwise':
            return shareToSplitwise(entry);
          case 'delete':
            return confirm(entry);
        }
      },
    );
  }
  async function restore() {
    if (!deleted || busy) return;
    setBusy(true);
    setError('');
    try {
      await save('/transactions/' + deleted.id + '/restore', {
        deletedAt: deleted.deletedAt,
      });
      setDeleted(null);
      nav.refresh();
      nav.notice('Entry restored');
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <DatedList
      entries={result.data || []}
      onRefresh={result.retry}
      header={
        <View style={{ gap: 14 }}>
          <View style={[row, { justifyContent: 'space-between' }]}>
            <T bold size={32}>
              Entries
            </T>
            <Button
              label="New entry"
              icon={Plus}
              busy={busy}
              onPress={() => nav.open({ kind: 'entry' })}
            />
          </View>
          <View
            style={[row, { justifyContent: 'space-between', flexWrap: 'wrap' }]}
          >
            <Button
              label={range.start || range.end ? rangeLabel(range) : 'All dates'}
              icon={CalendarDays}
              tone="light"
              onPress={() => chooseRange(range, setRange)}
            />
            {result.data && (
              <T color={colors.muted} size={13}>
                {entryCount(result.data.length)}
              </T>
            )}
          </View>
          {!!error && <ErrorBox text={error} />}
          {deleted && (
            <View style={[card, row, { flexWrap: 'wrap' }]}>
              <T style={{ flex: 1 }}>Entry deleted</T>
              <Button label="Undo" busy={busy} icon={Undo2} onPress={restore} />
              <IconButton
                label="Dismiss undo"
                icon={X}
                onPress={() => setDeleted(null)}
              />
            </View>
          )}
        </View>
      }
      empty={
        result.error ? (
          <ErrorBox text={result.error} retry={result.retry} />
        ) : !result.data ? (
          <Loading />
        ) : (
          <Blank
            text={
              range.start || range.end
                ? 'No entries in this period.'
                : 'No entries yet.'
            }
          />
        )
      }
      renderEntry={item => (
        <>
          <Pressable
            accessibilityRole="button"
            accessibilityHint="Edit entry"
            disabled={busy}
            onPress={() => nav.open({ kind: 'entry', entry: item })}
            style={styles.details}
          >
            <T bold size={18}>
              {money(item.amountInPaisa)}
            </T>
            <View style={styles.accounts}>
              <T size={14}>
                <T color={colors.amber} bold size={12}>
                  Credit{' '}
                </T>
                {item.creditAccountName}
              </T>
              <T size={14}>
                <T color={colors.teal} bold size={12}>
                  Debit{' '}
                </T>
                {item.debitAccountName}
              </T>
            </View>
            {!!item.description && (
              <T color={colors.muted} size={14}>
                {item.description}
              </T>
            )}
          </Pressable>
          <IconButton
            label="Entry actions"
            icon={MoreHorizontal}
            onPress={() => showActions(item)}
          />
        </>
      )}
    />
  );
}

const styles = StyleSheet.create({
  details: { flex: 1, gap: 2 },
  accounts: { ...row, flexWrap: 'wrap', rowGap: 2, columnGap: 16 },
});
