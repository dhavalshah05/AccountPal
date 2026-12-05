import React, { useState } from 'react';
import { FlatList, Pressable, TextInput, View } from 'react-native';
import { Pencil, Plus, Search } from 'lucide-react-native';
import { get } from './api';
import { uses, type Account } from './model';
import { useWorkspace } from './navigation';
import { Avatar, content } from './overview';
import {
  Blank,
  Button,
  c,
  card,
  ErrorBox,
  IconButton,
  Loading,
  row,
  T,
  useData,
} from './ui';

export function Accounts() {
  const nav = useWorkspace(),
    [term, setTerm] = useState('');
  const result = useData(
    () => get<Account[]>('/accounts'),
    String(nav.revision),
  );
  const rows =
    result.data?.filter(a =>
      a.name.toLowerCase().includes(term.trim().toLowerCase()),
    ) || [];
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
            <Search size={18} color={c.muted} />
            <TextInput
              accessibilityLabel="Search accounts"
              placeholder="Search accounts"
              placeholderTextColor={c.muted}
              value={term}
              onChangeText={setTerm}
              style={{
                flex: 1,
                color: c.ink,
                fontFamily: 'DMSans',
                minHeight: 44,
              }}
            />
          </View>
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
              term
                ? 'No matching accounts.'
                : 'Create your first account to start a ledger.'
            }
          />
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
              <T color={c.muted} size={13}>
                {!item.enabled ? 'Disabled · ' : ''}
                {uses[item.usage]}
              </T>
            </View>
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
