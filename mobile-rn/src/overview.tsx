import { usePickers } from './pickers';
import React, { useState } from 'react';
import { FlatList, Pressable, View, type ViewStyle } from 'react-native';
import {
  ArrowDownLeft,
  ArrowUpRight,
  ChevronRight,
  Plus,
  SlidersHorizontal,
  Wallet,
} from 'lucide-react-native';
import { get } from './api';
import {
  dateLabel,
  money,
  month,
  query,
  rangeLabel,
  side,
  type Balance,
  type Ledger,
  type Page,
  type Range,
} from './model';
import { useWorkspace } from './navigation';
import {
  BackTitle,
  Blank,
  Button,
  c,
  card,
  Chip,
  ErrorBox,
  Heading,
  IconButton,
  Loading,
  row,
  T,
  Tag,
  useData,
} from './ui';

export const content: ViewStyle = {
  paddingHorizontal: 20,
  paddingBottom: 28,
  gap: 12,
};
const orderNames = [
  'Name A–Z',
  'Name Z–A',
  'Highest balance',
  'Lowest balance',
];
export function Avatar({ name, index = 0 }: { name: string; index?: number }) {
  const colors = [c.pale, '#E6E9F6', c.peach, '#DFEDEF'];
  return (
    <View
      style={{
        width: 42,
        height: 42,
        borderRadius: 14,
        backgroundColor: colors[index % 4],
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <T bold size={18}>
        {name.trim().slice(0, 1).toLocaleUpperCase()}
      </T>
    </View>
  );
}
export function Overview() {
  const { chooseOption, chooseRange } = usePickers();
  const nav = useWorkspace();
  const [period, periodSet] = useState('This month'),
    [range, setRange] = useState<Range>(month),
    [order, setOrder] = useState(orderNames[0]);
  const path = query('/balances', { end: range.end });
  const result = useData(() => get<Balance[]>(path), path + nav.revision);
  const balances = result.data || [];
  const sorted = balances.slice().sort((a, b) => {
    if (order === orderNames[0]) return a.name.localeCompare(b.name);
    if (order === orderNames[1]) return b.name.localeCompare(a.name);
    const delta = BigInt(a.net) - BigInt(b.net);
    return (
      (delta < 0n ? -1 : delta > 0n ? 1 : 0) *
        (order === orderNames[2] ? -1 : 1) || a.name.localeCompare(b.name)
    );
  });
  let debit = 0n,
    credit = 0n;
  for (const item of balances) {
    const n = BigInt(item.net);
    if (n > 0n) debit += n;
    else credit -= n;
  }
  const header = (
    <View style={{ gap: 18 }}>
      <View style={[row, { justifyContent: 'space-between' }]}>
        <T bold size={34} style={{ letterSpacing: -1.4 }}>
          Overview
        </T>
        <Button
          label="New entry"
          icon={Plus}
          onPress={() => nav.open({ kind: 'entry' })}
        />
      </View>
      <View style={row}>
        {['This month', 'Lifetime', 'Custom'].map(p => (
          <Chip
            key={p}
            text={p}
            active={p === period}
            onPress={() => {
              if (p === 'Custom')
                chooseRange(
                  range,
                  r => {
                    setRange(r);
                    periodSet(r.start ? 'Custom' : 'Lifetime');
                  },
                  true,
                );
              else {
                periodSet(p);
                setRange(p === 'Lifetime' ? {} : month());
              }
            }}
          />
        ))}
      </View>
      <View
        style={{
          backgroundColor: c.navy,
          borderRadius: 24,
          padding: 22,
          gap: 17,
        }}
      >
        <View style={[row, { justifyContent: 'space-between' }]}>
          <T color={c.green} bold size={14}>
            Closing balances
          </T>
          <Wallet size={21} color={c.green} />
        </View>
        <View>
          <T color="white" bold size={33} style={{ letterSpacing: -1.3 }}>
            {result.data ? money(String(debit), true) : '—'}
          </T>
          <T color="#D4DDDE" size={14}>
            Debit balances
          </T>
        </View>
        <View style={{ height: 1, backgroundColor: '#49556A' }} />
        <View
          style={[row, { justifyContent: 'space-between', flexWrap: 'wrap' }]}
        >
          <T color="#D4DDDE">Credit balances</T>
          <T bold color="white">
            {result.data ? money(String(credit), true) : '—'}
          </T>
        </View>
      </View>
      <View>
        <Heading
          title="Account balances"
          action={
            <IconButton
              label="Sort accounts"
              icon={SlidersHorizontal}
              onPress={() =>
                chooseOption(
                  'Sort accounts',
                  orderNames.map(id => ({ id, label: id })),
                  setOrder,
                  order,
                )
              }
            />
          }
        />
        <T size={13} color={c.muted}>
          {period === 'Custom'
            ? rangeLabel(range)
            : range.end
            ? 'As of ' + dateLabel(range.end)
            : 'All dates'}
        </T>
      </View>
    </View>
  );
  return (
    <>
      <FlatList
        contentContainerStyle={content}
        data={sorted}
        keyExtractor={item => item.name}
        ListHeaderComponent={header}
        refreshing={false}
        onRefresh={result.retry}
        ListEmptyComponent={
          result.error ? (
            <ErrorBox text={result.error} retry={result.retry} />
          ) : !result.data ? (
            <Loading />
          ) : (
            <Blank
              text="Your ledger has no accounts yet."
              action={
                <Button
                  label="Add an account"
                  onPress={() => nav.open({ kind: 'account' })}
                />
              }
            />
          )
        }
        renderItem={({ item, index }) => (
          <Pressable
            accessibilityRole="button"
            onPress={() =>
              nav.open({
                kind: 'ledger',
                name: item.name,
                fromDashboard: true,
                range,
              })
            }
            style={[card, row]}
          >
            <Avatar name={item.name} index={index} />
            <T bold style={{ flex: 1 }}>
              {item.name}
            </T>
            <View style={{ alignItems: 'flex-end' }}>
              <T bold size={17}>
                {money(item.net, true)}
              </T>
              <T size={12} color={c.muted}>
                {side(item.net)}
              </T>
            </View>
            <ChevronRight size={16} color={c.muted} />
          </Pressable>
        )}
      />
    </>
  );
}
export function LedgerScreen({
  page,
}: {
  page: Extract<Page, { kind: 'ledger' }>;
}) {
  const nav = useWorkspace();
  const { chooseRange } = usePickers();
  const range = page.fromDashboard ? page.range : nav.totalsRange;
  const path = query('/ledger', {
    account: page.name,
    ...range,
    filterHistory: String(page.fromDashboard),
  });
  const result = useData(() => get<Ledger>(path), path + nav.revision),
    ledger = result.data;
  const totals = ledger
    ? page.fromDashboard
      ? [
          ['Opening balance', ledger.opening],
          ['Total debit', ledger.debit],
          ['Total credit', ledger.credit],
          ['Closing balance', ledger.closing],
        ]
      : [
          ['Total debit', ledger.debit],
          ['Total credit', ledger.credit],
          ['Net balance', ledger.net],
        ]
    : [];
  return (
    <>
      <FlatList
        data={ledger?.entries || []}
        keyExtractor={r => r.id}
        contentContainerStyle={content}
        onRefresh={result.retry}
        refreshing={false}
        ListHeaderComponent={
          <View style={{ gap: 16 }}>
            <BackTitle title={page.name} back={nav.back} />
            {ledger && (
              <Tag
                text={
                  ledger.account.enabled ? 'Active account' : 'Disabled account'
                }
              />
            )}
            <T color={c.muted}>{rangeLabel(range)}</T>
            {!page.fromDashboard && (
              <Button
                label="Filter totals"
                tone="light"
                onPress={() => chooseRange(range, nav.setTotalsRange)}
              />
            )}
            {ledger && (
              <View style={[card, { gap: 12 }]}>
                {totals.map(([label, value]) => (
                  <View
                    key={label}
                    style={[
                      row,
                      { justifyContent: 'space-between', flexWrap: 'wrap' },
                    ]}
                  >
                    <T color={c.muted}>{label}</T>
                    <T bold>
                      {money(value)}
                      {label.toLowerCase().includes('balance') && value !== '0'
                        ? ' ' + side(value)
                        : ''}
                    </T>
                  </View>
                ))}
              </View>
            )}
            <Heading title="Transaction history" />
          </View>
        }
        ListEmptyComponent={
          result.error ? (
            <ErrorBox text={result.error} retry={result.retry} />
          ) : !ledger ? (
            <Loading />
          ) : (
            <Blank text="No entries in this ledger view." />
          )
        }
        renderItem={({ item }) => (
          <View style={[card, { gap: 8 }]}>
            <T bold>{item.otherAccount}</T>
            <T color={c.muted} size={13}>
              {dateLabel(item.date)}
            </T>
            {item.debitInPaisa != null && (
              <View style={row}>
                <ArrowDownLeft size={16} color={c.teal} />
                <T>Debit · {money(item.debitInPaisa)}</T>
              </View>
            )}
            {item.creditInPaisa != null && (
              <View style={row}>
                <ArrowUpRight size={16} color={c.amber} />
                <T>Credit · {money(item.creditInPaisa)}</T>
              </View>
            )}
            {!!item.description && <T color={c.muted}>{item.description}</T>}
          </View>
        )}
      />
    </>
  );
}
