import React, { useEffect, useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { AccountConflict, get, save } from './api';
import { accountTypes, type AccountType } from './model';
import { usePickers } from './pickers';
import { useTheme } from './theme';
import {
  Brand,
  Button,
  ErrorBox,
  errorMessage,
  Heading,
  Loading,
  SelectField,
  T,
  useData,
} from './ui';

type Setup = {
  total: string;
  remaining: { id: string; name: string; enabled: boolean }[];
};

const options = (Object.keys(accountTypes) as AccountType[]).map(id => ({
  id,
  label: accountTypes[id],
}));

export function TypeField({
  label,
  value,
  select,
}: {
  label: string;
  value?: AccountType;
  select: (type: AccountType) => void;
}) {
  const { chooseOption } = usePickers();
  return (
    <SelectField
      label={label}
      value={value ? accountTypes[value] : 'Choose type'}
      onPress={() => chooseOption(label, options, select, value)}
    />
  );
}

export function AccountSetup({
  finished,
  logout,
}: {
  finished: () => Promise<void>;
  logout: () => Promise<void>;
}) {
  const { colors, card } = useTheme();
  const result = useData(() => get<Setup>('/account-setup'), 'account-setup');
  const setup = result.data;
  const [choices, setChoices] = useState<Record<string, AccountType>>({});
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (setup?.remaining.length === 0) finished();
  }, [setup, finished]);

  function refresh() {
    setError('');
    result.retry();
  }

  async function saveProgress() {
    const selected = setup?.remaining.filter(a => choices[a.id]);
    if (!selected?.length) throw Error('Choose at least one account type.');
    const batch = selected.map(({ id }) => ({ id, accountType: choices[id] }));
    try {
      const next = await save<Setup>('/account-setup', batch);
      if (next.remaining.length === 0) return finished();
      refresh();
    } catch (failure) {
      if (failure instanceof AccountConflict) result.retry();
      throw failure;
    }
  }

  async function run(action: () => Promise<void>) {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      await action();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <ScrollView contentContainerStyle={styles.page}>
      <Brand />
      <Heading title="Classify your accounts" />
      <T color={colors.muted}>
        Choose a type for every account to continue. Save progress and return
        any time.
      </T>
      <View style={[card, styles.examples]}>
        <T>Asset · Bank and cash</T>
        <T>Liability · Credit card and loans</T>
        <T>Income · Salary and interest</T>
        <T>Expense · Purchases and trips</T>
        <T>Equity · Opening balance</T>
      </View>
      {setup && (
        <T bold>
          {Number(setup.total) - setup.remaining.length} of {setup.total} saved
        </T>
      )}
      {!setup && !result.error && <Loading />}
      {setup?.remaining.map(account => (
        <TypeField
          key={account.id}
          label={account.name + (account.enabled ? '' : ' (disabled)')}
          value={choices[account.id]}
          select={type =>
            setChoices(current => ({ ...current, [account.id]: type }))
          }
        />
      ))}
      {!!result.error && <ErrorBox text={result.error} />}
      {!!error && <ErrorBox text={error} />}
      {setup && (
        <Button
          label="Save progress"
          busy={busy}
          onPress={() => run(saveProgress)}
        />
      )}
      <Button label="Refresh" tone="light" busy={busy} onPress={refresh} />
      <Button
        label="Sign out"
        tone="light"
        busy={busy}
        onPress={() => run(logout)}
      />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  page: { padding: 20, gap: 16 },
  examples: { gap: 6 },
});
