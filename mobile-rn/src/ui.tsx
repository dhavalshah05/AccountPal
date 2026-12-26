import { brand, useTheme } from './theme';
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

export const content: ViewStyle = {
  paddingHorizontal: 20,
  paddingBottom: 28,
  gap: 12,
};
export const row: ViewStyle = {
  flexDirection: 'row',
  alignItems: 'center',
  gap: 10,
};
export function T({
  children,
  size = 15,
  bold = false,
  color,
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
  const { colors } = useTheme();
  return (
    <Text
      selectable={selectable}
      style={[
        {
          fontFamily: bold ? 'DMSans_bold' : 'DMSans',
          fontSize: size,
          color: color ?? colors.ink,
        },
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
  const { colors } = useTheme();
  return (
    <Pressable
      accessibilityLabel={label}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => ({
        padding: 11,
        borderRadius: 16,
        backgroundColor: dark ? colors.primary : colors.surface,
        borderWidth: 1,
        borderColor: dark ? colors.primary : colors.line,
        opacity: pressed ? 0.7 : 1,
      })}
    >
      <Icon color={dark ? colors.onAccent : colors.ink} size={20} />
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
  const { colors } = useTheme();
  const [backgroundColor, color] = {
    dark: [colors.primary, colors.onAccent],
    light: [colors.surface, colors.ink],
    green: [brand.green, brand.onGreen],
    danger: [colors.red, colors.onAccent],
  }[tone];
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
        backgroundColor,
        borderWidth: tone === 'light' ? 1 : 0,
        borderColor: colors.line,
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
          backgroundColor: brand.navy,
          borderRadius: 10,
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <BookOpen color={brand.green} size={20} />
      </View>
      <T size={20} bold style={{ letterSpacing: -0.8 }}>
        AccountPal
      </T>
    </View>
  );
}
export function Tag({ text, warm = false }: { text: string; warm?: boolean }) {
  const { colors } = useTheme();
  return (
    <View
      style={{
        alignSelf: 'flex-start',
        backgroundColor: warm ? colors.peach : colors.pale,
        paddingHorizontal: 9,
        paddingVertical: 4,
        borderRadius: 9,
      }}
    >
      <T size={12} bold color={warm ? colors.amber : colors.teal}>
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
  const { colors, card } = useTheme();
  return (
    <View style={[card, { alignItems: 'center', gap: 14, padding: 22 }]}>
      <BookOpen size={24} color={colors.muted} />
      <T color={colors.muted}>{text}</T>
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
  const { colors } = useTheme();
  return (
    <View
      accessibilityLiveRegion="polite"
      style={{
        padding: 14,
        borderRadius: 12,
        backgroundColor: colors.errorSurface,
        gap: 10,
      }}
    >
      <T color={colors.red}>{text}</T>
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
  const { colors } = useTheme();
  return (
    <ActivityIndicator
      accessibilityLabel="Loading ledger"
      color={colors.teal}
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
  const { colors } = useTheme();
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
            style={[
              styles.tab,
              { borderBottomColor: active ? colors.teal : colors.line },
            ]}
          >
            <T bold size={14} color={active ? colors.teal : colors.muted}>
              {label}
            </T>
            <View
              style={[
                styles.count,
                { backgroundColor: active ? colors.teal : colors.surface },
              ]}
            >
              <T bold size={12} color={active ? colors.onAccent : colors.muted}>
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
  const { colors } = useTheme();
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
        backgroundColor: active ? colors.primary : colors.surface,
        borderColor: active ? colors.primary : colors.line,
        borderWidth: 1,
      }}
    >
      <T size={13} bold color={active ? colors.onAccent : colors.muted}>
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
  const { colors, fieldColors } = useTheme();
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
        placeholderTextColor={colors.muted}
        keyboardType={decimal ? 'decimal-pad' : 'default'}
        multiline={multiline}
        style={[
          styles.field,
          fieldColors,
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
  const { colors, fieldColors } = useTheme();
  return (
    <View style={{ gap: 7 }}>
      <T bold size={14}>
        {label}
      </T>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={label + ', ' + value}
        onPress={onPress}
        style={[
          styles.field,
          fieldColors,
          row,
          { justifyContent: 'space-between' },
        ]}
      >
        <T style={{ flex: 1 }}>{value}</T>
        <Icon size={18} color={colors.muted} />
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
  },
  count: {
    borderRadius: 10,
    paddingHorizontal: 7,
    paddingVertical: 2,
  },
  field: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: 13,
    paddingHorizontal: 14,
    paddingVertical: 11,
    fontFamily: 'DMSans',
    fontSize: 16,
  },
});
