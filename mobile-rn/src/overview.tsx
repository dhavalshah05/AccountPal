import { usePickers } from './pickers';
import React, { useState } from 'react';
import { FlatList, Pressable, View, type ViewStyle } from 'react-native';
import {
  ArrowDownLeft,
  ArrowUpRight,
  ChevronRight,
  Plus,
  SlidersHorizontal,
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
  AccountTabs,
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
function byName(a: Balance, b: Balance) {
  return a.name.localeCompare(b.name);
}

function displayedAmount(balance: Balance) {
  const amount = BigInt(balance.net);
  return amount < 0n ? -amount : amount;
}

function compareAmounts(a: Balance, b: Balance) {
  const first = displayedAmount(a);
  const second = displayedAmount(b);
  if (first === second) return 0;
  return first < second ? -1 : 1;
}

const balanceOrders: Record<string, (a: Balance, b: Balance) => number> = {
  'Name A–Z': byName,
  'Name Z–A': (a, b) => byName(b, a),
  'Highest balance': (a, b) => compareAmounts(b, a) || byName(a, b),
  'Lowest balance': (a, b) => compareAmounts(a, b) || byName(a, b),
};
const orderNames = Object.keys(balanceOrders);

function groupBalances(balances: Balance[]) {
  const groups: Record<string, Balance[]> = {
    Credit: [],
    Debit: [],
    Settled: [],
  };
  for (const balance of balances) {
    groups[side(balance.net)].push(balance);
  }
  return groups;
}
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
  const [selected, setSelected] = useState('Credit');
  const path = query('/balances', { end: range.end });
  const result = useData(() => get<Balance[]>(path), path + nav.revision);
  const balances = result.data || [];
  const groups = groupBalances(balances);
  const sorted = groups[selected].sort(balanceOrders[order]);
  const tabs = Object.keys(groups).map(label => ({
    label,
    count: groups[label].length,
  }));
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
      <AccountTabs tabs={tabs} selected={selected} onSelect={setSelected} />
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
          ) : balances.length > 0 ? (
            <Blank text={'No ' + selected.toLowerCase() + ' accounts.'} />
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
            <T bold size={17}>
              {money(item.net, true)}
            </T>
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
