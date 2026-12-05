import { usePickers } from './pickers';
import React, { useEffect, useRef, useState } from 'react';
import {
  Alert,
  Keyboard,
  KeyboardAvoidingView,
  ScrollView,
  Switch,
  View,
} from 'react-native';
import { Check } from 'lucide-react-native';
import { get, save } from './api';
import {
  decimal,
  eligible,
  paisa,
  today,
  uses,
  type Account,
  type Entry,
  type Usage,
} from './model';
import { useWorkspace } from './navigation';
import { content } from './overview';
import {
  BackTitle,
  Button,
  c,
  card,
  DateField,
  ErrorBox,
  errorMessage,
  Field,
  Loading,
  row,
  SelectField,
  T,
  useData,
} from './ui';

function Form({
  title,
  dirty,
  label,
  submit,
  children,
}: {
  title: string;
  dirty: boolean;
  label: string;
  submit: () => Promise<void>;
  children: React.ReactNode;
}) {
  const nav = useWorkspace();
  const [busy, setBusy] = useState(false),
    [error, setError] = useState('');
  const lock = useRef(false);
  function back() {
    if (lock.current) return true;
    if (!dirty) {
      nav.back();
      return true;
    }
    Alert.alert(
      'Discard changes?',
      'Your edits haven’t been saved.',
      [
        { text: 'Keep editing', style: 'cancel' },
        { text: 'Discard', style: 'destructive', onPress: nav.back },
      ],
      { cancelable: true },
    );
    return true;
  }
  useEffect(() => {
    nav.beforeBack.current = back;
    return () => {
      nav.beforeBack.current = null;
    };
  });
  async function send() {
    if (lock.current) return;
    lock.current = true;
    setBusy(true);
    setError('');
    Keyboard.dismiss();
    try {
      await submit();
      nav.done('Changes saved');
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }
  return (
    <KeyboardAvoidingView behavior="height" style={{ flex: 1 }}>
      <ScrollView
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={[content, { gap: 18 }]}
      >
        <BackTitle title={title} back={back} />
        <View pointerEvents={busy ? 'none' : 'auto'} style={{ gap: 18 }}>
          {children}
        </View>
        {!!error && <ErrorBox text={error} />}
        <Button
          label={busy ? 'Saving…' : label}
          busy={busy}
          icon={Check}
          onPress={send}
        />
      </ScrollView>
    </KeyboardAvoidingView>
  );
}
export function AccountForm({ account }: { account?: Account }) {
  const { chooseOption } = usePickers();
  const [name, setName] = useState(account?.name || ''),
    [usage, setUsage] = useState<Usage>(account?.usage || 'CREDIT_AND_DEBIT'),
    [enabled, setEnabled] = useState(account?.enabled ?? true);
  async function send() {
    if (!name.trim()) throw Error('Enter an account name.');
    await save(account ? '/accounts/' + account.id : '/accounts', {
      enabled,
      usage,
      ...(!account && { name: name.trim() }),
    });
  }
  return (
    <Form
      title={account ? 'Edit account' : 'New account'}
      dirty={
        name !== (account?.name || '') ||
        usage !== (account?.usage || 'CREDIT_AND_DEBIT') ||
        enabled !== (account?.enabled ?? true)
      }
      label="Save account"
      submit={send}
    >
      <Field
        label="Account name"
        value={name}
        onChange={setName}
        disabled={!!account}
        placeholder="e.g. Wallet"
      />
      <SelectField
        label="Allowed for"
        value={uses[usage]}
        onPress={() =>
          chooseOption(
            'Allowed for',
            (Object.keys(uses) as Usage[]).map(id => ({ id, label: uses[id] })),
            setUsage,
            usage,
          )
        }
      />
      <View style={[card, row]}>
        <View style={{ flex: 1 }}>
          <T bold>Enabled</T>
          <T color={c.muted} size={13}>
            Available for new entries
          </T>
        </View>
        <Switch
          accessibilityLabel="Account enabled"
          value={enabled}
          onValueChange={setEnabled}
          trackColor={{ true: c.teal }}
        />
      </View>
    </Form>
  );
}
export function EntryForm({ entry }: { entry?: Entry }) {
  const { chooseOption } = usePickers();
  const nav = useWorkspace(),
    result = useData(() => get<Account[]>('/accounts'), String(nav.revision));
  const [date, setDate] = useState(entry?.date || today()),
    [amount, setAmount] = useState(entry ? decimal(entry.amountInPaisa) : ''),
    [description, setDescription] = useState(entry?.description || '');
  const [credit, setCredit] = useState(entry?.creditAccountId || ''),
    [debit, setDebit] = useState(entry?.debitAccountId || '');
  const accounts = result.data || [],
    name = (id: string) =>
      accounts.find(a => a.id === id)?.name || 'Choose an account';
  const dirty =
    amount !== (entry ? decimal(entry.amountInPaisa) : '') ||
    date !== (entry?.date || today()) ||
    description !== (entry?.description || '') ||
    credit !== (entry?.creditAccountId || '') ||
    debit !== (entry?.debitAccountId || '');
  async function send() {
    const amountInPaisa = paisa(amount);
    if (!credit || !debit)
      throw Error('Select both a credit account and a debit account.');
    const changes = {
      date,
      amountInPaisa,
      description,
      creditAccountId: credit,
      debitAccountId: debit,
    };
    if (entry)
      await save('/transactions/' + entry.id + '/edit', {
        original: entry,
        changes,
      });
    else await save('/transactions', changes);
  }
  function chooseAccount(side: 'Credit' | 'Debit') {
    const isCredit = side === 'Credit';
    const choices = eligible(
      accounts,
      isCredit,
      isCredit ? entry?.creditAccountId : entry?.debitAccountId,
    );
    return chooseOption(
      side + ' account',
      choices.map(a => ({ id: a.id, label: a.name })),
      isCredit ? setCredit : setDebit,
      isCredit ? credit : debit,
      true,
    );
  }
  return (
    <Form
      title={entry ? 'Edit entry' : 'New entry'}
      dirty={dirty}
      label="Save entry"
      submit={send}
    >
      <Field
        label="Amount (₹)"
        value={amount}
        onChange={setAmount}
        decimal
        placeholder="0.00"
      />
      <DateField label="Entry date" value={date} set={setDate} />
      {result.error ? (
        <ErrorBox text={result.error} retry={result.retry} />
      ) : !result.data ? (
        <Loading />
      ) : (
        <>
          <SelectField
            label="Credit account"
            value={name(credit)}
            onPress={() => chooseAccount('Credit')}
          />
          <SelectField
            label="Debit account"
            value={name(debit)}
            onPress={() => chooseAccount('Debit')}
          />
          {!accounts.length && (
            <T color={c.muted}>
              Create an enabled account in Accounts before saving an entry.
            </T>
          )}
        </>
      )}
      <Field
        label="Description (optional)"
        value={description}
        onChange={setDescription}
        multiline
        placeholder="What was this entry for?"
      />
    </Form>
  );
}
