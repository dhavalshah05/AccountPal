import { brand, useTheme } from './theme';
import React, { useCallback, useEffect, useState } from 'react';
import { Alert, ScrollView, StyleSheet, TextInput, View } from 'react-native';
import { BrainCircuit, Pause, Play, RotateCcw } from 'lucide-react-native';
import NativeLedger from '../specs/NativeLedger';
import { useWorkspace } from './navigation';
import {
  BackTitle,
  Button,
  content,
  Chip,
  ErrorBox,
  Loading,
  row,
  T,
  Tag,
} from './ui';

type Metrics = {
  found: number;
  missed: number;
  falseAlarms: number;
  other: number;
  otpCount: number;
  otpErrors: number;
};
type Example = {
  id: string;
  pattern: string;
  expense: boolean;
  firstScore: number;
  score: number;
  count: number;
  version: number;
  time: number;
  pending: boolean;
};
type Run = {
  version: number;
  time: number;
  formats: number;
  accepted: boolean;
  metrics: Metrics;
};
type Summary = {
  paused: boolean;
  active: number;
  batchSize: number;
  shares: number;
  pending: number;
  seedExpenses: number;
  seedOthers: number;
  examples: Example[];
  history: Run[];
  test: Metrics;
  captureFailed: boolean;
};
type Action =
  | 'status'
  | 'train'
  | 'pause'
  | 'resume'
  | 'reset'
  | 'expense'
  | 'other'
  | 'test';
type Tab = 'Progress' | 'Review' | 'History' | 'Test SMS';
const tabs: Tab[] = ['Progress', 'Review', 'History', 'Test SMS'];
const percent = (value: number) => Math.round(value * 100) + '%';
const rate = (n: number, total: number) => (total ? percent(n / total) : '—');
const version = (n: number) => (n ? 'v' + n : 'Starter');
const date = (time: number) => new Date(time).toLocaleString();
const judgment = (score: number) =>
  (score >= 0.5 ? 'Expense' : 'Other') +
  ' · ' +
  percent(score) +
  ' expense score';
const missed = (example: Example) =>
  example.firstScore >= 0.5 !== example.expense;

function Stat({ label, value }: { label: string; value: string | number }) {
  const { colors } = useTheme();
  return (
    <View style={styles.flex}>
      <T size={22} bold>
        {value}
      </T>
      <T color={colors.muted} size={12}>
        {label}
      </T>
    </View>
  );
}

function Performance({ metrics }: { metrics: Metrics }) {
  const { found, missed: misses, falseAlarms, otpCount, otpErrors } = metrics;
  return (
    <View style={row}>
      <Stat label="Recall" value={rate(found, found + misses)} />
      <Stat label="Precision" value={rate(found, found + falseAlarms)} />
      <Stat label="OTPs flagged" value={otpErrors + ' / ' + otpCount} />
    </View>
  );
}

function Progress({ data }: { data: Summary }) {
  const { colors, card } = useTheme();
  const latest = data.examples[0];
  const expenses = data.examples.filter(item => item.expense);
  const recognized = expenses.filter(item => item.firstScore >= 0.5).length;
  return (
    <>
      {latest && (
        <View style={[card, styles.panel]}>
          <T bold>Latest share · {version(latest.version)}</T>
          <T color={colors.muted}>{latest.pattern}</T>
          <T bold size={17}>
            {judgment(latest.score)}
          </T>
          <T size={13} color={colors.muted}>
            Scored before learning · {date(latest.time)}
          </T>
        </View>
      )}
      <View style={[card, styles.panel]}>
        <T bold size={17}>
          Your messages
        </T>
        <View style={row}>
          <Stat label="Shares" value={data.shares} />
          <Stat label="Expense formats" value={expenses.length} />
          <Stat
            label="Other formats"
            value={data.examples.length - expenses.length}
          />
        </View>
        <T color={colors.muted}>
          {expenses.length
            ? 'Recognized ' +
              recognized +
              ' of ' +
              expenses.length +
              ' expense formats the first time they appeared.'
            : 'Share an expense to record the first prediction.'}
        </T>
        <T size={13} color={colors.muted}>
          Each new format starts as an expense. Correct a label in Review.
          Repeated formats count once for training.
        </T>
      </View>
      <View style={[card, styles.panel]}>
        <T bold size={17}>
          Synthetic test messages
        </T>
        <Performance metrics={data.test} />
        <T color={colors.muted} size={13}>
          {data.test.found + data.test.missed} expenses · {data.test.other}{' '}
          other messages. These results measure the active model on held-out
          examples, not your inbox.
        </T>
        <T color={colors.muted} size={13}>
          Starter training set · {data.seedExpenses} expenses and{' '}
          {data.seedOthers} other messages.
        </T>
      </View>
    </>
  );
}

function Review({
  data,
  correct,
}: {
  data: Summary;
  correct: (example: Example) => void;
}) {
  const { colors, card } = useTheme();
  const [mistakes, setMistakes] = useState(true);
  const [limit, setLimit] = useState(10);
  const items = mistakes ? data.examples.filter(missed) : data.examples;
  return (
    <>
      <View style={row}>
        <Chip
          text="First prediction missed"
          active={mistakes}
          onPress={() => setMistakes(true)}
        />
        <Chip
          text="All"
          active={!mistakes}
          onPress={() => setMistakes(false)}
        />
      </View>
      <T color={colors.muted}>
        Corrections apply to every message with the same masked format. They
        only affect local training.
      </T>
      {!items.length && <T>No formats to review here.</T>}
      {items.slice(0, limit).map(item => (
        <View key={item.id} style={[card, styles.panel]}>
          <View style={row}>
            <Tag
              warm={!item.expense}
              text={item.expense ? 'Expense' : 'Other'}
            />
            <T color={colors.muted} size={13}>
              {item.count} shared{item.pending ? ' · Pending' : ''}
            </T>
          </View>
          <T bold>{item.pattern}</T>
          <T color={colors.muted}>
            First prediction · {judgment(item.firstScore)}
          </T>
          <Button
            label={item.expense ? 'Mark as other' : 'Mark as expense'}
            tone="light"
            onPress={() => correct(item)}
          />
        </View>
      ))}
      {items.length > limit && (
        <Button
          label="Show more"
          tone="light"
          onPress={() => setLimit(limit + 10)}
        />
      )}
    </>
  );
}

function History({ data }: { data: Summary }) {
  const { colors, card } = useTheme();
  return (
    <>
      <T color={colors.muted}>
        Each run compares both models on the same synthetic validation set. More
        errors or more OTPs marked as expenses disqualify a candidate.
      </T>
      {!data.history.length && <T>Training runs will appear here.</T>}
      {data.history
        .slice()
        .reverse()
        .map(run => (
          <View key={run.version} style={[card, styles.panel]}>
            <View style={row}>
              <T bold size={18}>
                {version(run.version)}
              </T>
              <Tag
                text={
                  run.accepted
                    ? run.version === data.active
                      ? 'Active'
                      : 'Archived'
                    : 'Rejected'
                }
                warm={!run.accepted}
              />
              <T color={colors.muted} size={13}>
                {run.formats} formats
              </T>
            </View>
            <T color={colors.muted} size={13}>
              {date(run.time)}
            </T>
            <Performance metrics={run.metrics} />
          </View>
        ))}
    </>
  );
}

export function LearningScreen() {
  const { colors, card } = useTheme();
  const { back, profile } = useWorkspace();
  const [data, setData] = useState<Summary>();
  const [tab, setTab] = useState<Tab>('Progress');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [text, setText] = useState('');
  const [prediction, setPrediction] = useState<number>();
  const run = useCallback(
    async (action: Action, value = '') => {
      setError('');
      setBusy(true);
      try {
        const result = JSON.parse(
          await NativeLedger.learning(profile.googleId, action, value),
        );
        if (action === 'test') setPrediction(result.score);
        else {
          setData(result);
          setPrediction(undefined);
          if (action === 'reset') {
            setText('');
            setTab('Progress');
          }
        }
      } catch {
        setError(
          'Could not access local learning data. Expense sharing is unaffected.',
        );
      } finally {
        setBusy(false);
      }
    },
    [profile.googleId],
  );
  useEffect(() => {
    run('status');
  }, [run]);
  function reset() {
    Alert.alert(
      'Reset on-device learning?',
      'Remove this account’s examples, corrections and history from this phone and start with the starter model. Your ledger and upload queue stay unchanged.',
      [
        { text: 'Cancel', style: 'cancel' },
        { text: 'Reset', style: 'destructive', onPress: () => run('reset') },
      ],
    );
  }
  const last = data?.history[data.history.length - 1];
  return (
    <ScrollView
      contentContainerStyle={content}
      keyboardShouldPersistTaps="handled"
    >
      <BackTitle title="AI learning" back={back} />
      {!!error && <ErrorBox text={error} retry={() => run('status')} />}
      {!data && busy && <Loading />}
      {data && (
        <>
          <View style={styles.hero}>
            <View style={row}>
              <BrainCircuit size={24} color={brand.green} />
              <T color={brand.onNavy} bold size={18} style={styles.flex}>
                {version(data.active)} · {data.paused ? 'Paused' : 'Learning'}
              </T>
            </View>
            <T color={brand.onNavy}>
              On-device logistic regression. Predictions never block or send
              messages.
            </T>
            <View style={styles.track}>
              <View
                style={[
                  styles.fill,
                  {
                    width: `${Math.min(
                      100,
                      (data.pending * 100) / data.batchSize,
                    )}%` as const,
                  },
                ]}
              />
            </View>
            <T color={brand.green} bold>
              {data.pending} / {data.batchSize} formats toward the next run
            </T>
            {last && (
              <T color={brand.onNavy} size={13}>
                Last run · {date(last.time)}
                {last.accepted ? '' : ' · Rejected'}
              </T>
            )}
            <View style={row}>
              {data.pending > 0 && (
                <View style={styles.flex}>
                  <Button
                    label="Train now"
                    tone="green"
                    busy={busy}
                    onPress={() => run('train')}
                  />
                </View>
              )}
              <View style={styles.flex}>
                <Button
                  label={data.paused ? 'Resume' : 'Pause'}
                  tone="light"
                  busy={busy}
                  icon={data.paused ? Play : Pause}
                  onPress={() => run(data.paused ? 'resume' : 'pause')}
                />
              </View>
            </View>
          </View>
          {data.captureFailed && (
            <T color={colors.red}>
              A share could not be saved for learning. The upload queue is
              separate.
            </T>
          )}
          <ScrollView
            horizontal
            showsHorizontalScrollIndicator={false}
            contentContainerStyle={row}
          >
            {tabs.map(name => (
              <Chip
                key={name}
                text={name}
                active={tab === name}
                onPress={() => setTab(name)}
              />
            ))}
          </ScrollView>
          {tab === 'Progress' && <Progress data={data} />}
          {tab === 'History' && <History data={data} />}
          {tab === 'Review' && (
            <Review
              data={data}
              correct={item => run(item.expense ? 'other' : 'expense', item.id)}
            />
          )}
          {tab === 'Test SMS' && (
            <View style={[card, styles.panel]}>
              <T bold>Test the active model</T>
              <T color={colors.muted}>
                This test stays on your phone and doesn’t train the model.
              </T>
              <TextInput
                accessibilityLabel="SMS to test"
                placeholder="Paste an SMS"
                placeholderTextColor={colors.muted}
                multiline
                editable={!busy}
                value={text}
                onChangeText={value => {
                  setText(value);
                  setPrediction(undefined);
                }}
                autoCorrect={false}
                autoComplete="off"
                importantForAutofill="noExcludeDescendants"
                style={[
                  styles.input,
                  { borderColor: colors.line, color: colors.ink },
                ]}
              />
              {!!text.trim() && (
                <Button
                  label="Predict"
                  busy={busy}
                  onPress={() => run('test', text)}
                />
              )}
              {prediction !== undefined && (
                <T bold color={colors.teal}>
                  {judgment(prediction)}
                </T>
              )}
            </View>
          )}
        </>
      )}
      {(data || !!error) && (
        <Button
          label="Reset learning"
          tone="light"
          icon={RotateCcw}
          onPress={reset}
          busy={busy}
        />
      )}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  hero: { backgroundColor: brand.navy, borderRadius: 22, padding: 20, gap: 14 },
  panel: { gap: 12 },
  flex: { flex: 1 },
  track: {
    height: 7,
    backgroundColor: '#445268',
    borderRadius: 6,
    overflow: 'hidden',
  },
  fill: { backgroundColor: brand.green, height: 7, borderRadius: 6 },
  input: {
    minHeight: 100,
    padding: 12,
    borderRadius: 12,
    borderWidth: 1,
    textAlignVertical: 'top',
    fontSize: 16,
  },
});
