import { usePickers } from './pickers';
import React, { useEffect, useImperativeHandle, useRef, useState } from 'react';
import {
  Alert,
  Animated,
  Easing,
  Pressable,
  SectionList,
  StyleSheet,
  useAnimatedValue,
  View,
  type ScrollViewProps,
} from 'react-native';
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

function groupByDate(entries: Entry[]) {
  const byDate: Record<string, Entry[]> = {};
  for (const entry of entries) {
    if (!byDate[entry.date]) byDate[entry.date] = [];
    byDate[entry.date].push(entry);
  }
  return Object.entries(byDate).map(([key, data]) => ({ key, data }));
}

function entryCount(count: number) {
  return count === 1 ? '1 entry' : count + ' entries';
}

const roundedRadius = 9;

function useDateHeaderRadius(scroll: Animated.Value, top: number) {
  const radius = useAnimatedValue(roundedRadius);
  const pinned = useRef(false);
  const offset = useRef(0);

  useEffect(() => {
    function update(value: number) {
      offset.current = value;
      const atTop = value >= top;
      if (pinned.current === atTop) return;
      pinned.current = atTop;
      Animated.timing(radius, {
        toValue: atTop ? 0 : roundedRadius,
        duration: 150,
        easing: Easing.out(Easing.quad),
        useNativeDriver: true,
      }).start();
    }
    update(offset.current);
    const listener = scroll.addListener(({ value }) => update(value));
    return () => scroll.removeListener(listener);
  }, [radius, scroll, top]);
  return radius;
}

function stickyOffset(
  scroll: Animated.Value,
  top: number,
  nextTop: number | undefined,
  height: number,
) {
  if (!height) return 0;
  // The next date pushes this one away once their edges meet.
  const limit = (nextTop ?? 0) - top - height;
  const distance = limit > 0 ? limit : 1;
  return scroll.interpolate({
    inputRange: [top, top + distance],
    outputRange: [0, distance],
    extrapolateLeft: 'clamp',
    extrapolateRight: limit > 0 ? 'clamp' : 'extend',
  });
}

export const StickyDateHeader: NonNullable<
  ScrollViewProps['StickyHeaderComponent']
> = ({ children, ref, onLayout, scrollAnimatedValue, nextHeaderLayoutY }) => {
  const [layout, setLayout] = useState({ y: Infinity, height: 0 });
  const [nextTop, setNextTop] = useState(nextHeaderLayoutY);
  useImperativeHandle(ref, () => ({ setNextHeaderY: setNextTop }), []);
  const borderRadius = useDateHeaderRadius(scrollAnimatedValue, layout.y);
  const translateY = stickyOffset(
    scrollAnimatedValue,
    layout.y,
    nextTop,
    layout.height,
  );

  return (
    <Animated.View
      onLayout={event => {
        setLayout(event.nativeEvent.layout);
        onLayout(event);
      }}
      style={[styles.stickyDate, { borderRadius, transform: [{ translateY }] }]}
    >
      {children}
    </Animated.View>
  );
};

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
      <SectionList
        contentContainerStyle={styles.list}
        ListHeaderComponentStyle={styles.header}
        sections={groupByDate(result.data || [])}
        stickySectionHeadersEnabled
        StickyHeaderComponent={StickyDateHeader}
        renderSectionHeader={({ section }) => (
          <View accessible accessibilityRole="header" style={styles.dateHeader}>
            <T bold size={14} color={c.teal}>
              {dateLabel(section.key)}
            </T>
            <T size={13} color={c.teal}>
              {entryCount(section.data.length)}
            </T>
          </View>
        )}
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
                  {entryCount(result.data.length)}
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
        renderItem={({ item, index }) => (
          <View style={[styles.entry, index > 0 && styles.divider]}>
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
                  <T color={c.amber} bold size={12}>
                    Credit{' '}
                  </T>
                  {item.creditAccountName}
                </T>
                <T size={14}>
                  <T color={c.teal} bold size={12}>
                    Debit{' '}
                  </T>
                  {item.debitAccountName}
                </T>
              </View>
              {!!item.description && (
                <T color={c.muted} size={14}>
                  {item.description}
                </T>
              )}
            </Pressable>
            <IconButton
              label="Entry actions"
              icon={MoreHorizontal}
              onPress={() => showActions(item)}
            />
          </View>
        )}
      />
    </>
  );
}

const styles = StyleSheet.create({
  list: { ...content, gap: 0 },
  header: { marginBottom: 12 },
  stickyDate: { backgroundColor: c.pale, zIndex: 10 },
  dateHeader: {
    ...row,
    justifyContent: 'space-between',
    paddingHorizontal: 10,
    paddingVertical: 7,
    flexWrap: 'wrap',
  },
  entry: {
    ...row,
    alignItems: 'flex-start',
    paddingVertical: 7,
  },
  divider: { borderTopWidth: 1, borderColor: c.line },
  details: { flex: 1, gap: 2 },
  accounts: { ...row, flexWrap: 'wrap', rowGap: 2, columnGap: 16 },
});
