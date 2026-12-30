import { useTheme } from './theme';
import React, {
  createContext,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import {
  BackHandler,
  Keyboard,
  Pressable,
  StyleSheet,
  View,
  useWindowDimensions,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import BottomSheet, {
  BottomSheetBackdrop,
  BottomSheetFlatList,
  BottomSheetScrollView,
  BottomSheetTextInput,
  useBottomSheetTimingConfigs,
  type BottomSheetBackdropProps,
} from '@gorhom/bottom-sheet';
import { Check, Search, X } from 'lucide-react-native';
import { Button, DateField, ErrorBox, Heading, IconButton, row, T } from './ui';
import type { Range } from './model';

type Option<T extends string = string> = { id: T; label: string };
type Options = {
  kind: 'options';
  title: string;
  items: Option[];
  current?: string;
  searchable: boolean;
  select: (index: number) => void;
};
type Dates = {
  kind: 'dates';
  range: Range;
  both: boolean;
  apply: (range: Range) => void;
};
type Pickers = {
  chooseOption: <T extends string>(
    title: string,
    items: Option<T>[],
    select: (id: T) => void,
    current?: T,
    searchable?: boolean,
  ) => void;
  chooseRange: (
    range: Range,
    apply: (range: Range) => void,
    both?: boolean,
  ) => void;
};
const PickerContext = createContext<Pickers | null>(null);
export function usePickers() {
  const pickers = useContext(PickerContext);
  if (!pickers) throw Error('Missing picker provider');
  return pickers;
}

export function PickerProvider({ children }: { children: React.ReactNode }) {
  const [request, setRequest] = useState<Options | Dates | null>(null);
  const pickers = useMemo<Pickers>(
    () => ({
      chooseOption(title, items, select, current, searchable = false) {
        Keyboard.dismiss();
        setRequest({
          kind: 'options',
          title,
          items,
          current,
          searchable,
          select: index => select(items[index].id),
        });
      },
      chooseRange(range, apply, both = false) {
        Keyboard.dismiss();
        setRequest({ kind: 'dates', range, apply, both });
      },
    }),
    [],
  );
  return (
    <PickerContext.Provider value={pickers}>
      <View
        style={styles.fill}
        importantForAccessibility={request ? 'no-hide-descendants' : 'auto'}
        pointerEvents={request ? 'none' : 'auto'}
      >
        {children}
      </View>
      {request && (
        <PickerSheet request={request} closed={() => setRequest(null)} />
      )}
    </PickerContext.Provider>
  );
}

function backdrop(props: BottomSheetBackdropProps) {
  return (
    <BottomSheetBackdrop
      {...props}
      appearsOnIndex={0}
      disappearsOnIndex={-1}
      opacity={0.32}
      pressBehavior="close"
      accessibilityLabel="Dismiss picker"
    />
  );
}

type Finish = (action: () => void) => void;

function PickerSheet({
  request,
  closed,
}: {
  request: Options | Dates;
  closed: () => void;
}) {
  const { colors } = useTheme();
  const sheet = useRef<BottomSheet>(null);
  const pending = useRef<(() => void) | null>(null);
  const { height, fontScale } = useWindowDimensions();
  const { bottom, top } = useSafeAreaInsets();
  const animation = useBottomSheetTimingConfigs({ duration: 160 });
  const desiredHeight =
    request.kind === 'dates'
      ? 420
      : 104 +
        (request.searchable ? 64 : 0) +
        54 * Math.max(1, request.items.length);
  const sheetHeight = Math.min(
    height - top,
    height * 0.84,
    desiredHeight * Math.max(1, fontScale) + bottom,
  );
  const snapPoints = useMemo(() => [sheetHeight], [sheetHeight]);
  useEffect(() => {
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      sheet.current?.close();
      return true;
    });
    return () => sub.remove();
  }, []);
  const finish: Finish = action => {
    if (pending.current) return;
    pending.current = action;
    Keyboard.dismiss();
    sheet.current?.forceClose();
  };
  function didClose() {
    const action = pending.current;
    pending.current = null;
    closed();
    action?.();
  }
  return (
    <BottomSheet
      ref={sheet}
      index={0}
      snapPoints={snapPoints}
      containerHeight={height}
      enableDynamicSizing={false}
      animationConfigs={animation}
      enablePanDownToClose
      enableOverDrag={false}
      backdropComponent={backdrop}
      backgroundStyle={{ backgroundColor: colors.paper }}
      handleIndicatorStyle={[styles.handle, { backgroundColor: colors.muted }]}
      keyboardBehavior="interactive"
      keyboardBlurBehavior="restore"
      android_keyboardInputMode="adjustResize"
      enableBlurKeyboardOnGesture
      accessible={false}
      onClose={didClose}
    >
      <View style={styles.header}>
        <Heading
          title={request.kind === 'dates' ? 'Date range' : request.title}
          action={
            <IconButton
              label="Close picker"
              icon={X}
              onPress={() => sheet.current?.close()}
            />
          }
        />
      </View>
      {request.kind === 'dates' ? (
        <RangeForm request={request} finish={finish} bottom={bottom} />
      ) : (
        <OptionList request={request} finish={finish} bottom={bottom} />
      )}
    </BottomSheet>
  );
}

function OptionList({
  request,
  finish,
  bottom,
}: {
  request: Options;
  finish: Finish;
  bottom: number;
}) {
  const { colors } = useTheme();
  const [search, setSearch] = useState('');
  const matches = useMemo(() => {
    const query = search.trim().toLowerCase();
    return request.items
      .map((item, index) => ({ ...item, index }))
      .filter(item => item.label.toLowerCase().includes(query));
  }, [request.items, search]);
  return (
    <>
      {request.searchable && (
        <View
          style={[
            styles.search,
            { backgroundColor: colors.surface, borderColor: colors.line },
          ]}
        >
          <Search size={18} color={colors.muted} />
          <BottomSheetTextInput
            style={[styles.input, { color: colors.ink }]}
            placeholder="Find an account"
            accessibilityLabel="Find an account"
            placeholderTextColor={colors.muted}
            value={search}
            onChangeText={setSearch}
            returnKeyType="search"
          />
        </View>
      )}
      <BottomSheetFlatList
        data={matches}
        keyExtractor={item => item.id}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={{
          paddingHorizontal: 20,
          paddingBottom: bottom + 12,
        }}
        ListEmptyComponent={<T color={colors.muted}>No matching accounts.</T>}
        renderItem={({ item }) => (
          <Pressable
            accessibilityRole={
              request.searchable || request.current !== undefined
                ? 'radio'
                : 'button'
            }
            accessibilityLabel={item.label}
            accessibilityState={{ selected: item.id === request.current }}
            android_ripple={{ color: colors.pale }}
            style={[styles.option, { borderColor: colors.line }]}
            onPress={() => finish(() => request.select(item.index))}
          >
            <T style={styles.fill}>{item.label}</T>
            {item.id === request.current && (
              <Check color={colors.teal} size={19} />
            )}
          </Pressable>
        )}
      />
    </>
  );
}

function RangeForm({
  request,
  finish,
  bottom,
}: {
  request: Dates;
  finish: Finish;
  bottom: number;
}) {
  const [range, setRange] = useState(request.range);
  const [error, setError] = useState('');
  function apply() {
    if (request.both && (!range.start || !range.end))
      return setError('Choose both dates.');
    if (range.start && range.end && range.start > range.end)
      return setError('End date must be on or after start date.');
    finish(() => request.apply(range));
  }
  return (
    <BottomSheetScrollView
      contentContainerStyle={{
        paddingHorizontal: 20,
        paddingBottom: bottom + 12,
        gap: 12,
      }}
    >
      <DateField
        label="Start date"
        value={range.start}
        set={start => {
          setRange({ ...range, start });
          setError('');
        }}
      />
      <DateField
        label="End date"
        value={range.end}
        set={end => {
          setRange({ ...range, end });
          setError('');
        }}
      />
      {!!error && <ErrorBox text={error} />}
      <Button label="Apply dates" onPress={apply} />
      <Button
        label="Clear dates"
        tone="light"
        onPress={() => finish(() => request.apply({}))}
      />
    </BottomSheetScrollView>
  );
}
const styles = StyleSheet.create({
  fill: { flex: 1 },
  handle: { width: 36 },
  header: { paddingHorizontal: 20, paddingBottom: 8 },
  search: {
    ...row,
    marginHorizontal: 20,
    marginBottom: 10,
    paddingHorizontal: 12,
    borderRadius: 12,
    borderWidth: 1,
  },
  input: { flex: 1, minHeight: 46, fontSize: 16 },
  option: {
    ...row,
    minHeight: 54,
    borderBottomWidth: StyleSheet.hairlineWidth,
    paddingVertical: 10,
  },
});
