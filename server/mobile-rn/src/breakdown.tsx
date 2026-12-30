import React from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { ChevronRight } from 'lucide-react-native';
import {
  changedMessage,
  loadBreakdown,
  type AccountLine,
  type BreakdownPage,
  type Section,
} from './breakdownData';
import {
  dateLabel,
  metricLabels,
  rangeLabel,
  signedMoney,
  type Metric,
} from './model';
import { useWorkspace } from './navigation';
import { brand, useTheme } from './theme';
import {
  BackTitle,
  Button,
  content,
  ErrorBox,
  Loading,
  row,
  T,
  useData,
} from './ui';

const explanation: Record<Metric, string> = {
  income: 'Income received minus reversals',
  expenses: 'Spending minus refunds and contributions',
  assets: 'Balances across asset accounts, including any overdrafts',
  liabilities: 'Outstanding balances minus any overpayments',
  netWorth: 'Assets minus liabilities',
};

function format(value: bigint) {
  return signedMoney(String(value));
}

function calculation(line: AccountLine, income: boolean) {
  if (!line.activity) return '';
  const { debit, credit } = line.activity;
  const debits = format(debit) + ' debited';
  const credits = format(credit) + ' credited';
  return income ? credits + ' − ' + debits : debits + ' − ' + credits;
}

function AccountGroup({
  group,
  page,
}: {
  group: Section;
  page: BreakdownPage;
}) {
  const { colors, card } = useTheme();
  const nav = useWorkspace();
  const { metric, range } = page;
  const period = metric === 'income' || metric === 'expenses';
  function openAccount(name: string) {
    nav.open({
      kind: 'ledger',
      name,
      fromDashboard: true,
      range: period ? range : { end: range.end },
    });
  }
  return (
    <View style={[card, styles.group]}>
      <View style={styles.heading}>
        <T bold size={17} style={styles.name}>
          {group.title}
        </T>
        {metric === 'netWorth' && (
          <T bold size={17}>
            {format(group.total)}
          </T>
        )}
      </View>
      {!group.lines.length && (
        <T color={colors.muted}>
          {period ? 'No entries in this period.' : 'No accounts in this group.'}
        </T>
      )}
      {group.lines.map(line => (
        <Pressable
          key={line.name}
          accessibilityRole="button"
          accessibilityHint="Open account ledger"
          onPress={() => openAccount(line.name)}
          style={({ pressed }) => [
            styles.account,
            { borderColor: colors.line, opacity: pressed ? 0.6 : 1 },
          ]}
        >
          <View style={styles.heading}>
            <T bold style={styles.name}>
              {line.name}
            </T>
            <T bold color={line.amount < 0n ? colors.amber : colors.ink}>
              {format(line.amount)}
            </T>
            <ChevronRight size={16} color={colors.muted} />
          </View>
          {line.activity && (
            <T size={13} color={colors.muted}>
              {calculation(line, metric === 'income')}
            </T>
          )}
        </Pressable>
      ))}
    </View>
  );
}

export function BreakdownScreen({ page }: { page: BreakdownPage }) {
  const nav = useWorkspace();
  const { metric, summary, range } = page;
  const period = metric === 'income' || metric === 'expenses';
  const asOf = range.end ? 'As of ' + dateLabel(range.end) : 'All dates';
  const result = useData(() => loadBreakdown(page), metric + nav.revision);
  return (
    <ScrollView contentContainerStyle={content}>
      <BackTitle title={metricLabels[metric]} back={nav.back} />
      <View style={styles.total}>
        <T bold size={14} color={brand.green}>
          {period ? rangeLabel(range) : asOf}
        </T>
        <T bold size={30} color={brand.onNavy}>
          {signedMoney(summary[metric])}
        </T>
        <T color="#D4DDDE">{explanation[metric]}</T>
        {metric === 'netWorth' && (
          <T bold color={brand.onNavy}>
            {signedMoney(summary.assets) +
              ' − ' +
              (summary.liabilities.startsWith('-')
                ? '(' + signedMoney(summary.liabilities) + ')'
                : signedMoney(summary.liabilities))}
          </T>
        )}
      </View>
      {result.error === changedMessage ? (
        <>
          <ErrorBox text={result.error} />
          <Button
            label="Refresh Overview"
            onPress={() => {
              nav.refresh();
              nav.back();
            }}
          />
        </>
      ) : result.error ? (
        <ErrorBox text={result.error} retry={result.retry} />
      ) : !result.data ? (
        <Loading />
      ) : (
        result.data.map(group => (
          <AccountGroup key={group.title} group={group} page={page} />
        ))
      )}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  total: { backgroundColor: brand.navy, borderRadius: 24, padding: 20, gap: 8 },
  heading: { ...row, flexWrap: 'wrap', justifyContent: 'space-between' },
  name: { flexGrow: 1, flexShrink: 1, flexBasis: 110 },
  group: { gap: 10, paddingBottom: 10 },
  account: {
    borderTopWidth: StyleSheet.hairlineWidth,
    paddingTop: 13,
    paddingBottom: 6,
    minHeight: 48,
    gap: 5,
  },
});
