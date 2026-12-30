import { useTheme } from './theme';
import React, { useState } from 'react';
import { FlatList, Pressable, TextInput, View } from 'react-native';
import { Pencil, Plus, Search, X } from 'lucide-react-native';
import { get } from './api';
import { accountTypes, uses, type Account } from './model';
import { useWorkspace } from './navigation';
import { Avatar } from './overview';
import {
  AccountTabs,
  Blank,
  Button,
  content,
  ErrorBox,
  IconButton,
  Loading,
  row,
  T,
  Tag,
  useData,
} from './ui';

export function Accounts() {
  const { colors, card } = useTheme();
  const nav = useWorkspace();
  const [term, setTerm] = useState('');
  const [selected, setSelected] = useState('All');
  const result = useData(
    () => get<Account[]>('/accounts'),
    String(nav.revision),
  );
  const accounts = result.data || [];
  const search = term.trim().toLowerCase();
  const enabled = accounts.filter(account => account.enabled);
  const disabled = accounts.filter(account => !account.enabled);
  const groups: Record<string, Account[]> = {
    All: accounts,
    Enabled: enabled,
    Disabled: disabled,
  };
  const current = groups[selected];
  const rows = search
    ? accounts.filter(account => account.name.toLowerCase().includes(search))
    : current;
  let emptyMessage = 'No ' + selected.toLowerCase() + ' accounts.';
  if (!accounts.length)
    emptyMessage = 'Create your first account to start a ledger.';
  if (search) emptyMessage = 'No matching accounts.';
  return (
    <FlatList
      contentContainerStyle={content}
      data={rows}
      keyExtractor={a => a.id}
      onRefresh={result.retry}
      refreshing={false}
      keyboardShouldPersistTaps="handled"
      ListHeaderComponent={
        <View style={{ gap: 16 }}>
          <View style={[row, { justifyContent: 'space-between' }]}>
            <T bold size={32}>
              Accounts
            </T>
            <Button
              label="Add account"
              icon={Plus}
              onPress={() => nav.open({ kind: 'account' })}
            />
          </View>
          <View style={[card, row, { paddingVertical: 5 }]}>
            <Search size={18} color={colors.muted} />
            <TextInput
              accessibilityLabel="Search accounts"
              placeholder="Search accounts"
              placeholderTextColor={colors.muted}
              value={term}
              onChangeText={setTerm}
              style={{
                flex: 1,
                color: colors.ink,
                fontFamily: 'DMSans',
                minHeight: 44,
              }}
            />
            {!!term && (
              <IconButton
                label="Clear search"
                icon={X}
                onPress={() => setTerm('')}
              />
            )}
          </View>
          {!search && (
            <AccountTabs
              tabs={Object.entries(groups).map(([label, group]) => ({
                label,
                count: group.length,
              }))}
              selected={selected}
              onSelect={setSelected}
            />
          )}
        </View>
      }
      ListEmptyComponent={
        result.error ? (
          <ErrorBox text={result.error} retry={result.retry} />
        ) : !result.data ? (
          <Loading />
        ) : (
          <Blank text={emptyMessage} />
        )
      }
      renderItem={({ item, index }) => (
        <View style={[card, row, { padding: 12 }]}>
          <Pressable
            accessibilityRole="button"
            style={[row, { flex: 1, paddingVertical: 5 }]}
            onPress={() =>
              nav.open({
                kind: 'ledger',
                name: item.name,
                range: nav.totalsRange,
                fromDashboard: false,
              })
            }
          >
            <Avatar name={item.name} index={index} />
            <View style={{ flex: 1 }}>
              <T bold>{item.name}</T>
              <T color={colors.muted} size={13}>
                {accountTypes[item.accountType]} · {uses[item.usage]}
              </T>
            </View>
            {(!!search || (selected === 'All' && !item.enabled)) && (
              <Tag
                text={item.enabled ? 'Enabled' : 'Disabled'}
                warm={!item.enabled}
              />
            )}
          </Pressable>
          <IconButton
            label={'Edit ' + item.name}
            icon={Pencil}
            onPress={() => nav.open({ kind: 'account', account: item })}
          />
        </View>
      )}
    />
  );
}
