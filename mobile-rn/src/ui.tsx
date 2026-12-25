import React, { useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
  type TextStyle,
  type ViewStyle,
} from 'react-native';
import {
  ArrowLeft,
  BookOpen,
  CalendarDays,
  ChevronDown,
  type LucideIcon,
} from 'lucide-react-native';
import { pickDate } from './api';
import { dateLabel, today } from './model';

export const c = {
  paper: '#F8F8F2',
  white: '#FFFFFF',
  ink: '#19233D',
  navy: '#202C47',
  muted: '#536271',
  line: '#DDE1DB',
  green: '#C4EEA0',
  teal: '#246850',
  pale: '#E5F0E5',
  amber: '#86501F',
  peach: '#F8EAD9',
  red: '#9F3035',
};
export const row: ViewStyle = {
  flexDirection: 'row',
  alignItems: 'center',
  gap: 10,
};
export const card: ViewStyle = {
  backgroundColor: c.white,
  borderWidth: 1,
  borderColor: c.line,
  borderRadius: 20,
  padding: 16,
};
export function T({
  children,
  size = 15,
  bold = false,
  color = c.ink,
  style,
  selectable = false,
}: {
  children: React.ReactNode;
  size?: number;
  bold?: boolean;
  color?: string;
  style?: TextStyle;
  selectable?: boolean;
}) {
  return (
    <Text
      selectable={selectable}
      style={[
        { fontFamily: bold ? 'DMSans_bold' : 'DMSans', fontSize: size, color },
        style,
      ]}
    >
      {children}
    </Text>
  );
}
export function IconButton({
  icon: Icon,
  label,
  onPress,
  dark = false,
}: {
  icon: LucideIcon;
  label: string;
  onPress: () => void;
  dark?: boolean;
}) {
  return (
    <Pressable
      accessibilityLabel={label}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => ({
        padding: 11,
        borderRadius: 16,
        backgroundColor: dark ? c.navy : c.white,
        borderWidth: 1,
        borderColor: dark ? c.navy : c.line,
        opacity: pressed ? 0.7 : 1,
      })}
    >
      <Icon color={dark ? c.white : c.ink} size={20} />
    </Pressable>
  );
}
export function Button({
  label,
  onPress,
  icon: Icon,
  tone = 'dark',
  busy = false,
}: {
  label: string;
  onPress: () => void;
  icon?: LucideIcon;
  tone?: 'dark' | 'light' | 'green' | 'danger';
  busy?: boolean;
}) {
  const bg = { dark: c.navy, light: c.white, green: c.green, danger: c.red }[
    tone
  ];
  const color = tone === 'dark' || tone === 'danger' ? c.white : c.ink;
  return (
    <Pressable
      accessibilityRole="button"
      disabled={busy}
      onPress={onPress}
      style={({ pressed }) => ({
        ...row,
        justifyContent: 'center',
        paddingHorizontal: 16,
        minHeight: 47,
        borderRadius: 15,
        backgroundColor: bg,
        borderWidth: tone === 'light' ? 1 : 0,
        borderColor: c.line,
        opacity: pressed || busy ? 0.7 : 1,
      })}
    >
      {busy ? (
        <ActivityIndicator color={color} />
      ) : (
        Icon && <Icon size={18} color={color} />
      )}
      <T bold color={color}>
        {label}
      </T>
    </Pressable>
  );
}
export function Heading({
  title,
  action,
}: {
  title: string;
  action?: React.ReactNode;
}) {
  return (
    <View style={[row, { justifyContent: 'space-between' }]}>
      <T size={23} bold style={{ flexShrink: 1, letterSpacing: -0.7 }}>
        {title}
      </T>
      {action}
    </View>
  );
}
export function Brand() {
  return (
    <View style={row}>
      <View
        style={{
          height: 33,
          width: 33,
          backgroundColor: c.navy,
          borderRadius: 10,
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <BookOpen color={c.green} size={20} />
      </View>
      <T size={20} bold style={{ letterSpacing: -0.8 }}>
        AccountPal
      </T>
    </View>
  );
}
export function Tag({ text, warm = false }: { text: string; warm?: boolean }) {
  return (
    <View
      style={{
        alignSelf: 'flex-start',
        backgroundColor: warm ? c.peach : c.pale,
        paddingHorizontal: 9,
        paddingVertical: 4,
        borderRadius: 9,
      }}
    >
      <T size={12} bold color={warm ? c.amber : c.teal}>
        {text}
      </T>
    </View>
  );
}
export function Blank({
  text,
  action,
}: {
  text: string;
  action?: React.ReactNode;
}) {
  return (
    <View style={[card, { alignItems: 'center', gap: 14, padding: 22 }]}>
      <BookOpen size={24} color={c.muted} />
      <T color={c.muted}>{text}</T>
      {action}
    </View>
  );
}
export function ErrorBox({
  text,
  retry,
}: {
  text: string;
  retry?: () => void;
}) {
  return (
    <View
      accessibilityLiveRegion="polite"
      style={{
        padding: 14,
        borderRadius: 12,
        backgroundColor: '#FAE9E7',
        gap: 10,
      }}
    >
      <T color={c.red}>{text}</T>
      {retry && <Button label="Try again" tone="light" onPress={retry} />}
    </View>
  );
}
export function errorMessage(e: unknown) {
  return e instanceof Error ? e.message : 'Could not complete the request.';
}
export function useData<T>(load: () => Promise<T>, key: string) {
  const [state, setState] = useState<{ key: string; data?: T; error?: string }>(
    { key: '' },
  );
  const [attempt, retry] = useState(0);
  const loadRef = React.useRef(load);
  loadRef.current = load;
  useEffect(() => {
    let active = true;
    setState({ key });
    loadRef
      .current()
      .then(data => {
        if (active) setState({ key, data });
      })
      .catch(e => {
        if (active) setState({ key, error: errorMessage(e) });
      });
    return () => {
      active = false;
    };
  }, [key, attempt]);
  return {
    ...(state.key === key ? state : {}),
    retry: () => retry(v => v + 1),
  };
}
export function Loading() {
  return (
    <ActivityIndicator
      accessibilityLabel="Loading ledger"
      color={c.teal}
      style={{ margin: 28 }}
    />
  );
}
export function AccountTabs({
  tabs,
  selected,
  onSelect,
}: {
  tabs: { label: string; count: number }[];
  selected: string;
  onSelect: (label: string) => void;
}) {
  return (
    <View accessibilityRole="tablist" style={styles.tabs}>
      {tabs.map(({ label, count }) => {
        const active = selected === label;
        return (
          <Pressable
            key={label}
            accessibilityRole="tab"
            accessibilityLabel={label + ', ' + count}
            accessibilityState={{ selected: active }}
            onPress={() => onSelect(label)}
            style={[styles.tab, active && styles.selectedTab]}
          >
            <T bold size={14} color={active ? c.teal : c.muted}>
              {label}
            </T>
            <View style={[styles.count, active && styles.selectedCount]}>
              <T bold size={12} color={active ? c.white : c.muted}>
                {count}
              </T>
            </View>
          </Pressable>
        );
      })}
    </View>
  );
}
export function Chip({
  text,
  active,
  onPress,
}: {
  text: string;
  active: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ selected: active }}
      onPress={onPress}
      style={{
        minHeight: 44,
        justifyContent: 'center',
        paddingHorizontal: 13,
        borderRadius: 14,
        backgroundColor: active ? c.navy : c.white,
        borderColor: active ? c.navy : c.line,
        borderWidth: 1,
      }}
    >
      <T size={13} bold color={active ? c.white : c.muted}>
        {text}
      </T>
    </Pressable>
  );
}
export function Field({
  label,
  value,
  onChange,
  placeholder,
  decimal = false,
  multiline = false,
  disabled = false,
}: {
  label: string;
  value: string;
  onChange: (v: string) => void;
  placeholder?: string;
  decimal?: boolean;
  multiline?: boolean;
  disabled?: boolean;
}) {
  return (
    <View style={{ gap: 7 }}>
      <T bold size={14}>
        {label}
      </T>
      <TextInput
        accessibilityLabel={label}
        value={value}
        editable={!disabled}
        onChangeText={onChange}
        placeholder={placeholder}
        placeholderTextColor={c.muted}
        keyboardType={decimal ? 'decimal-pad' : 'default'}
        multiline={multiline}
        style={[
          styles.field,
          { minHeight: multiline ? 76 : 48, opacity: disabled ? 0.7 : 1 },
        ]}
      />
    </View>
  );
}
export function SelectField({
  label,
  value,
  onPress,
  icon: Icon = ChevronDown,
}: {
  label: string;
  value: string;
  onPress: () => void;
  icon?: LucideIcon;
}) {
  return (
    <View style={{ gap: 7 }}>
      <T bold size={14}>
        {label}
      </T>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={label + ', ' + value}
        onPress={onPress}
        style={[styles.field, row, { justifyContent: 'space-between' }]}
      >
        <T style={{ flex: 1 }}>{value}</T>
        <Icon size={18} color={c.muted} />
      </Pressable>
    </View>
  );
}
export function DateField({
  label,
  value,
  set,
}: {
  label: string;
  value?: string;
  set: (date: string) => void;
}) {
  async function choose() {
    const date = await pickDate(value || today());
    if (date) set(date);
  }
  return (
    <SelectField
      label={label}
      value={value ? dateLabel(value) : 'Any date'}
      icon={CalendarDays}
      onPress={choose}
    />
  );
}
export function BackTitle({
  title,
  back,
}: {
  title: string;
  back: () => void;
}) {
  return (
    <View style={row}>
      <IconButton label="Back" icon={ArrowLeft} onPress={back} />
      <T bold size={26} style={{ flex: 1, letterSpacing: -1 }}>
        {title}
      </T>
    </View>
  );
}
const styles = StyleSheet.create({
  tabs: { flexDirection: 'row' },
  tab: {
    ...row,
    flex: 1,
    minHeight: 44,
    paddingVertical: 8,
    justifyContent: 'center',
    flexWrap: 'wrap',
    gap: 5,
    borderBottomWidth: 2,
    borderBottomColor: c.line,
  },
  selectedTab: { borderBottomColor: c.teal },
  count: {
    backgroundColor: c.white,
    borderRadius: 10,
    paddingHorizontal: 7,
    paddingVertical: 2,
  },
  selectedCount: { backgroundColor: c.teal },
  field: {
    minHeight: 48,
    backgroundColor: c.white,
    borderColor: c.line,
    borderWidth: 1,
    borderRadius: 13,
    paddingHorizontal: 14,
    paddingVertical: 11,
    color: c.ink,
    fontFamily: 'DMSans',
    fontSize: 16,
  },
});
