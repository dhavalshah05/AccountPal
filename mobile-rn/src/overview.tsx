import { brand, useTheme } from './theme';
import { usePickers } from './pickers';
import React, { useState } from 'react';
import {
  FlatList,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  View,
} from 'react-native';
import { ChevronRight, Plus, SlidersHorizontal } from 'lucide-react-native';
import { DatedList } from './DatedList';
import { get } from './api';
import { highestExpenseFirst } from './breakdownData';
import {
  dateLabel,
  money,
  month,
  query,
  rangeLabel,
  side,
  metricLabels,
  type Metric,
  type Balance,
  type Summary,
  signedMoney,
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
  Chip,
  content,
  ErrorBox,
  Heading,
  IconButton,
  Loading,
  row,
  T,
  Tag,
  useData,
} from './ui';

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
  const { colors } = useTheme();
  const backgrounds = [colors.pale, colors.lavender, colors.peach, colors.aqua];
  return (
    <View
      style={{
        width: 42,
        height: 42,
        borderRadius: 14,
        backgroundColor: backgrounds[index % backgrounds.length],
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
function ReportRow({
  label,
  amount,
  dark = false,
  onPress,
}: {
  label: string;
  amount: string;
  dark?: boolean;
  onPress?: () => void;
}) {
  const { colors } = useTheme();
  const value = signedMoney(amount);
  const line = (
    <View style={[row, reportStyles.line]}>
      <T color={dark ? '#D4DDDE' : colors.muted} style={reportStyles.label}>
        {label}
      </T>
      <T bold color={dark ? brand.onNavy : colors.ink}>
        {value}
      </T>
      {onPress && (
        <ChevronRight size={17} color={dark ? brand.green : colors.muted} />
      )}
    </View>
  );
  if (!onPress) return line;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label + ', ' + value}
      accessibilityHint="View calculation by account"
      style={({ pressed }) => [
        reportStyles.link,
        pressed && reportStyles.pressed,
      ]}
      onPress={onPress}
    >
      {line}
    </Pressable>
  );
}

function Report({ summary, range }: { summary: Summary; range: Range }) {
  const { colors, card } = useTheme();
  const nav = useWorkspace();
  function metricRow(metric: Metric) {
    return (
      <ReportRow
        label={metricLabels[metric]}
        amount={summary[metric]}
        dark={metric === 'income' || metric === 'expenses'}
        onPress={() => nav.open({ kind: 'breakdown', metric, range, summary })}
      />
    );
  }
  return (
    <View style={reportStyles.report}>
      <View style={reportStyles.activity}>
        <T color={brand.green} bold size={14}>
          {rangeLabel(range)}
        </T>
        <T color="white" bold size={32}>
          {signedMoney(summary.savings)}
        </T>
        <T color="#D4DDDE">Savings</T>
        <View style={reportStyles.divider} />
        <View>
          {metricRow('income')}
          {metricRow('expenses')}
        </View>
      </View>
      <View style={[card, reportStyles.section]}>
        <T bold size={18}>
          Financial position
        </T>
        <T size={13} color={colors.muted}>
          {range.end ? 'As of ' + dateLabel(range.end) : 'All dates'}
        </T>
        <View>
          {metricRow('assets')}
          {metricRow('liabilities')}
        </View>
        <View
          style={[reportStyles.divider, { backgroundColor: colors.line }]}
        />
        {metricRow('netWorth')}
      </View>
      <View style={[card, reportStyles.section]}>
        <T bold size={18}>
          Expenses by account
        </T>
        <T size={13} color={colors.muted}>
          {rangeLabel(range)}
        </T>
        {summary.breakdown.length === 0 && (
          <T color={colors.muted}>No expense accounts yet.</T>
        )}
        {[...summary.breakdown].sort(highestExpenseFirst).map(item => (
          <ReportRow key={item.id} label={item.name} amount={item.amount} />
        ))}
      </View>
    </View>
  );
}

const reportStyles = StyleSheet.create({
  line: { justifyContent: 'space-between', flexWrap: 'wrap' },
  link: { minHeight: 44, justifyContent: 'center' },
  pressed: { opacity: 0.6 },
  label: { flex: 1, minWidth: 86 },
  report: { gap: 14 },
  activity: {
    backgroundColor: brand.navy,
    borderRadius: 24,
    padding: 20,
    gap: 12,
  },
  divider: { height: 1, backgroundColor: '#49556A' },
  section: { gap: 12 },
});

export function useReportPeriod() {
  const { chooseRange } = usePickers();
  const [label, setLabel] = useState('This month');
  const [range, setRange] = useState<Range>(month);

  function select(next: string) {
    if (next === 'Custom') {
      chooseRange(
        range,
        dates => {
          setRange(dates);
          setLabel(dates.start ? 'Custom' : 'Lifetime');
        },
        true,
      );
      return;
    }
    setLabel(next);
    setRange(next === 'Lifetime' ? {} : month());
  }

  const controls = (
    <View style={row}>
      {['This month', 'Lifetime', 'Custom'].map(option => (
        <Chip
          key={option}
          text={option}
          active={label === option}
          onPress={() => select(option)}
        />
      ))}
    </View>
  );
  return { range, controls };
}

type ReportProps = { period: ReturnType<typeof useReportPeriod> };

export function Overview({ period }: ReportProps) {
  const nav = useWorkspace();
  const path = query('/summary', period.range);
  const result = useData(() => get<Summary>(path), path + '#' + nav.revision);
  return (
    <ScrollView
      contentContainerStyle={content}
      refreshControl={
        <RefreshControl refreshing={false} onRefresh={result.retry} />
      }
    >
      <View style={[row, { justifyContent: 'space-between' }]}>
        <T bold size={32}>
          Overview
        </T>
        <Button
          label="New entry"
          icon={Plus}
          onPress={() => nav.open({ kind: 'entry' })}
        />
      </View>
      {period.controls}
      {result.error ? (
        <ErrorBox text={result.error} retry={result.retry} />
      ) : result.data ? (
        <Report summary={result.data} range={period.range} />
      ) : (
        <Loading />
      )}
    </ScrollView>
  );
}

export function Balances({ period }: ReportProps) {
  const { colors, card } = useTheme();
  const { chooseOption } = usePickers();
  const nav = useWorkspace();
  const [order, setOrder] = useState(orderNames[0]);
  const [selected, setSelected] = useState('Credit');
  const { range } = period;
  const path = query('/balances', { end: range.end });
  const result = useData(() => get<Balance[]>(path), path + '#' + nav.revision);
  const balances = result.data || [];
  const groups = groupBalances(balances);
  const sorted = groups[selected].sort(balanceOrders[order]);
  const tabs = Object.keys(groups).map(label => ({
    label,
    count: groups[label].length,
  }));
  const header = (
    <View style={{ gap: 18 }}>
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
      {period.controls}
      <View>
        <T size={13} color={colors.muted}>
          {range.end ? 'As of ' + dateLabel(range.end) : 'All dates'}
        </T>
      </View>
      <AccountTabs tabs={tabs} selected={selected} onSelect={setSelected} />
    </View>
  );
  return (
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
          <ChevronRight size={16} color={colors.muted} />
        </Pressable>
      )}
    />
  );
}

export function LedgerScreen({
  page,
}: {
  page: Extract<Page, { kind: 'ledger' }>;
}) {
  const { colors, card } = useTheme();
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
    <DatedList
      entries={ledger?.entries || []}
      onRefresh={result.retry}
      header={
        <View style={styles.header}>
          <BackTitle title={page.name} back={nav.back} />
          <View style={styles.summaryRow}>
            <View style={styles.period}>
              {ledger && (
                <Tag
                  text={
                    ledger.account.enabled
                      ? 'Active account'
                      : 'Disabled account'
                  }
                  warm={!ledger.account.enabled}
                />
              )}
              <T size={13} color={colors.muted}>
                {rangeLabel(range)}
              </T>
            </View>
            {!page.fromDashboard && (
              <Button
                label="Filter totals"
                tone="light"
                onPress={() => chooseRange(range, nav.setTotalsRange)}
              />
            )}
          </View>
          {ledger && (
            <View style={[card, styles.totals]}>
              {totals.map(([label, value]) => (
                <View key={label} style={styles.summaryRow}>
                  <T color={colors.muted}>{label}</T>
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
      empty={
        result.error ? (
          <ErrorBox text={result.error} retry={result.retry} />
        ) : !ledger ? (
          <Loading />
        ) : (
          <Blank text="No entries in this ledger view." />
        )
      }
      renderEntry={item => (
        <View style={styles.posting}>
          {item.debitInPaisa != null && (
            <LedgerAmount amount={item.debitInPaisa} direction="Debit" />
          )}
          {item.creditInPaisa != null && (
            <LedgerAmount amount={item.creditInPaisa} direction="Credit" />
          )}
          <T size={14}>{item.otherAccount}</T>
          {!!item.description && (
            <T size={14} color={colors.muted}>
              {item.description}
            </T>
          )}
        </View>
      )}
    />
  );
}

function LedgerAmount({
  amount,
  direction,
}: {
  amount: string;
  direction: 'Credit' | 'Debit';
}) {
  const { colors } = useTheme();
  return (
    <View style={styles.amount}>
      <T bold size={18}>
        {money(amount)}
      </T>
      <T
        bold
        size={12}
        color={direction === 'Debit' ? colors.teal : colors.amber}
      >
        {direction}
      </T>
    </View>
  );
}

const styles = StyleSheet.create({
  header: { gap: 12 },
  summaryRow: {
    ...row,
    justifyContent: 'space-between',
    flexWrap: 'wrap',
    rowGap: 4,
  },
  period: { flexGrow: 1, flexBasis: 150, gap: 4 },
  totals: { gap: 6, paddingVertical: 12 },
  posting: { flex: 1, gap: 2 },
  amount: { ...row, flexWrap: 'wrap', rowGap: 2 },
});
