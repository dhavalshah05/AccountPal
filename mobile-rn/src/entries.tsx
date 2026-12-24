import { usePickers } from './pickers';
import React, { useState } from 'react';
import { Alert, FlatList, Pressable, View } from 'react-native';
import {
  ArrowLeftRight,
  CalendarDays,
  MoreHorizontal,
  Plus,
  Undo2,
  X,
} from 'lucide-react-native';
import { get, save } from './api';
import {
  dateLabel,
  money,
  query,
  rangeLabel,
  type Entry,
  type Range,
} from './model';
import { useWorkspace } from './navigation';
import { content } from './overview';
import {
  Blank,
  Button,
  c,
  card,
  ErrorBox,
  errorMessage,
  IconButton,
  Loading,
  row,
  T,
  useData,
} from './ui';

export function Entries() {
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
        { id: 'delete', label: 'Delete entry' },
      ],
      id => {
        if (id === 'edit') nav.open({ kind: 'entry', entry });
        else confirm(entry);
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
    <>
      <FlatList
        contentContainerStyle={content}
        data={result.data || []}
        keyExtractor={e => e.id}
        onRefresh={result.retry}
        refreshing={false}
        ListHeaderComponent={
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
              style={[
                row,
                { justifyContent: 'space-between', flexWrap: 'wrap' },
              ]}
            >
              <Button
                label={
                  range.start || range.end ? rangeLabel(range) : 'All dates'
                }
                icon={CalendarDays}
                tone="light"
                onPress={() => chooseRange(range, setRange)}
              />
              {result.data && (
                <T color={c.muted} size={13}>
                  {result.data.length}{' '}
                  {result.data.length === 1 ? 'entry' : 'entries'}
                </T>
              )}
            </View>
            {!!error && <ErrorBox text={error} />}
            {deleted && (
              <View style={[card, row, { flexWrap: 'wrap' }]}>
                <T style={{ flex: 1 }}>Entry deleted</T>
                <Button
                  label="Undo"
                  busy={busy}
                  icon={Undo2}
                  onPress={restore}
                />
                <IconButton
                  label="Dismiss undo"
                  icon={X}
                  onPress={() => setDeleted(null)}
                />
              </View>
            )}
          </View>
        }
        ListEmptyComponent={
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
        renderItem={({ item }) => (
          <View style={[card, { gap: 11 }]}>
            <View style={[row, { justifyContent: 'space-between' }]}>
              <View style={{ flex: 1 }}>
                <T size={13} color={c.muted}>
                  {dateLabel(item.date)}
                </T>
                <T bold size={24} style={{ letterSpacing: -0.7 }}>
                  {money(item.amountInPaisa)}
                </T>
              </View>
              <IconButton
                label="Entry actions"
                icon={MoreHorizontal}
                onPress={() => showActions(item)}
              />
            </View>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={'Edit entry ' + money(item.amountInPaisa)}
              onPress={() => {
                if (!busy) nav.open({ kind: 'entry', entry: item });
              }}
              style={[
                row,
                { backgroundColor: c.paper, borderRadius: 12, padding: 12 },
              ]}
            >
              <View style={{ flex: 1 }}>
                <T color={c.amber} bold size={12}>
                  Credit
                </T>
                <T>{item.creditAccountName}</T>
              </View>
              <ArrowLeftRight size={16} color={c.muted} />
              <View style={{ flex: 1 }}>
                <T bold size={12} color={c.teal}>
                  Debit
                </T>
                <T>{item.debitAccountName}</T>
              </View>
            </Pressable>
            {!!item.description && <T color={c.muted}>{item.description}</T>}
          </View>
        )}
      />
    </>
  );
}
