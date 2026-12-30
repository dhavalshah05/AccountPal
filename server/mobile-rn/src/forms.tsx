import { useTheme } from './theme';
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
import { AccountConflict, get, save } from './api';
import { TypeField } from './setup';
import {
  accountTypes,
  type AccountType,
  decimal,
  eligible,
  paisa,
  today,
  uses,
  type Account,
  type Entry,
  type Draft,
  type Usage,
} from './model';
import { useWorkspace } from './navigation';
import {
  BackTitle,
  Button,
  content,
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
  confirmation,
  children,
}: {
  title: string;
  dirty: boolean;
  label: string;
  submit: () => Promise<void>;
  confirmation?: string;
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
  function review() {
    if (!confirmation) return send();
    Alert.alert('Change account type?', confirmation, [
      { text: 'Cancel', style: 'cancel' },
      { text: 'Confirm change', onPress: send },
    ]);
  }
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
          onPress={review}
        />
      </ScrollView>
    </KeyboardAvoidingView>
  );
}
export function AccountForm({ account }: { account?: Account }) {
  const { colors, card } = useTheme();
  const { chooseOption } = usePickers();
  const nav = useWorkspace();
  const [accountType, setAccountType] = useState<AccountType | undefined>(
    account?.accountType,
  );
  const changed = account && accountType && accountType !== account.accountType;
  const confirmation = changed
    ? `Change ${account.name} from ${accountTypes[account.accountType]} to ${
        accountTypes[accountType]
      }? This will recalculate past reports. Your transactions will stay unchanged.`
    : undefined;
  const [name, setName] = useState(account?.name || ''),
    [usage, setUsage] = useState<Usage>(account?.usage || 'CREDIT_AND_DEBIT'),
    [enabled, setEnabled] = useState(account?.enabled ?? true);
  async function send() {
    if (!name.trim()) throw Error('Enter an account name.');
    if (!accountType) throw Error('Choose an account type.');
    try {
      await save(account ? '/accounts/' + account.id : '/accounts', {
        enabled,
        usage,
        accountType,
        previousType: account?.accountType,
        ...(!account && { name: name.trim() }),
      });
    } catch (error) {
      if (error instanceof AccountConflict) nav.refresh();
      throw error;
    }
  }
  return (
    <Form
      title={account ? 'Edit account' : 'New account'}
      dirty={
        accountType !== account?.accountType ||
        name !== (account?.name || '') ||
        usage !== (account?.usage || 'CREDIT_AND_DEBIT') ||
        enabled !== (account?.enabled ?? true)
      }
      confirmation={confirmation}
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
      <TypeField
        label="Account type"
        value={accountType}
        select={setAccountType}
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
          <T color={colors.muted} size={13}>
            Available for new entries
          </T>
        </View>
        <Switch
          accessibilityLabel="Account enabled"
          value={enabled}
          onValueChange={setEnabled}
          trackColor={{ true: colors.teal }}
        />
      </View>
    </Form>
  );
}
export function EntryForm({ entry, draft }: { entry?: Entry; draft?: Draft }) {
  const { colors, card } = useTheme();
  const [remember, setRemember] = useState(true);
  const [confirmed, setConfirmed] = useState(false);
  const [duplicate, setDuplicate] = useState(!!draft?.duplicate);
  const initial = entry ?? draft;
  const initialDescription = entry?.description ?? draft?.merchant ?? '';
  const { chooseOption } = usePickers();
  const nav = useWorkspace(),
    result = useData(() => get<Account[]>('/accounts'), String(nav.revision));
  const [date, setDate] = useState(initial?.date || today()),
    [amount, setAmount] = useState(
      initial?.amountInPaisa ? decimal(initial.amountInPaisa) : '',
    ),
    [description, setDescription] = useState(initialDescription);
  const [credit, setCredit] = useState(initial?.creditAccountId || ''),
    [debit, setDebit] = useState(initial?.debitAccountId || '');
  const accounts = result.data || [],
    name = (id: string) =>
      accounts.find(a => a.id === id)?.name || 'Choose an account';
  const dirty =
    amount !== (initial?.amountInPaisa ? decimal(initial.amountInPaisa) : '') ||
    date !== (initial?.date || today()) ||
    description !== initialDescription ||
    credit !== (initial?.creditAccountId || '') ||
    debit !== (initial?.debitAccountId || '');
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
    if (draft) {
      try {
        await save('/inbox/' + draft.id + '/approve', {
          entry: changes,
          remember,
          confirmDuplicate: confirmed,
        });
      } catch (error) {
        if (errorMessage(error).toLowerCase().includes('same date'))
          setDuplicate(true);
        throw error;
      }
      return;
    }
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
      title={draft ? 'Review expense' : entry ? 'Edit entry' : 'New entry'}
      dirty={dirty}
      label={draft ? 'Approve expense' : 'Save entry'}
      submit={send}
    >
      {draft && (
        <View style={[card, { gap: 6 }]}>
          <T bold>{draft.merchant || 'Bank alert'}</T>
          <T color={colors.muted}>
            {draft.source || 'Check the payment account'} · AI suggestion
          </T>
          {duplicate && (
            <T color={colors.red}>
              Possible duplicate. Check the date and amount against your
              entries.
            </T>
          )}
        </View>
      )}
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
            <T color={colors.muted}>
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
      {draft && (draft.source || draft.merchant) && (
        <View style={[row, card]}>
          <View style={{ flex: 1, gap: 5 }}>
            <T bold>Remember choices</T>
            <T color={colors.muted} size={13}>
              {[
                draft.source && draft.source + ' → ' + name(credit),
                draft.merchant && draft.merchant + ' → ' + name(debit),
              ]
                .filter(Boolean)
                .join('\n')}
            </T>
          </View>
          <Switch
            accessibilityLabel="Remember choices"
            value={remember}
            onValueChange={setRemember}
          />
        </View>
      )}
      {draft && duplicate && (
        <View style={[row, card]}>
          <T style={{ flex: 1 }}>This is a separate expense</T>
          <Switch
            accessibilityLabel="Confirm separate expense"
            value={confirmed}
            onValueChange={setConfirmed}
          />
        </View>
      )}
    </Form>
  );
}
