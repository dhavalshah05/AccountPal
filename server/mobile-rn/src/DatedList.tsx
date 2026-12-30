import { useTheme } from './theme';
import React, { useEffect, useImperativeHandle, useRef, useState } from 'react';
import {
  Animated,
  Easing,
  SectionList,
  StyleSheet,
  useAnimatedValue,
  View,
  type ScrollViewProps,
} from 'react-native';
import { dateLabel } from './model';
import { content, row, T } from './ui';

function groupByDate<Item extends { date: string }>(entries: Item[]) {
  const byDate: Record<string, Item[]> = {};
  for (const entry of entries) {
    if (!byDate[entry.date]) byDate[entry.date] = [];
    byDate[entry.date].push(entry);
  }
  return Object.entries(byDate).map(([key, data]) => ({ key, data }));
}

export function entryCount(count: number) {
  return count === 1 ? '1 entry' : count + ' entries';
}

const roundedRadius = 9;

function useDateHeaderRadius(scroll: Animated.Value, top: number) {
  const radius = useAnimatedValue(roundedRadius);
  const pinned = useRef(false);
  const offset = useRef(0);

  useEffect(() => {
    function update(value: number) {
      offset.current = value;
      const atTop = value >= top;
      if (pinned.current === atTop) return;
      pinned.current = atTop;
      Animated.timing(radius, {
        toValue: atTop ? 0 : roundedRadius,
        duration: 150,
        easing: Easing.out(Easing.quad),
        useNativeDriver: true,
      }).start();
    }
    update(offset.current);
    const listener = scroll.addListener(({ value }) => update(value));
    return () => scroll.removeListener(listener);
  }, [radius, scroll, top]);
  return radius;
}

function stickyOffset(
  scroll: Animated.Value,
  top: number,
  nextTop: number | undefined,
  height: number,
) {
  if (!height) return 0;
  // The next date pushes this one away once their edges meet.
  const limit = (nextTop ?? 0) - top - height;
  const distance = limit > 0 ? limit : 1;
  return scroll.interpolate({
    inputRange: [top, top + distance],
    outputRange: [0, distance],
    extrapolateLeft: 'clamp',
    extrapolateRight: limit > 0 ? 'clamp' : 'extend',
  });
}

export const StickyDateHeader: NonNullable<
  ScrollViewProps['StickyHeaderComponent']
> = ({ children, ref, onLayout, scrollAnimatedValue, nextHeaderLayoutY }) => {
  const { colors } = useTheme();
  const [layout, setLayout] = useState({ y: Infinity, height: 0 });
  const [nextTop, setNextTop] = useState(nextHeaderLayoutY);
  useImperativeHandle(ref, () => ({ setNextHeaderY: setNextTop }), []);
  const borderRadius = useDateHeaderRadius(scrollAnimatedValue, layout.y);
  const translateY = stickyOffset(
    scrollAnimatedValue,
    layout.y,
    nextTop,
    layout.height,
  );

  return (
    <Animated.View
      onLayout={event => {
        setLayout(event.nativeEvent.layout);
        onLayout(event);
      }}
      style={[
        styles.stickyDate,
        {
          backgroundColor: colors.pale,
          borderRadius,
          transform: [{ translateY }],
        },
      ]}
    >
      {children}
    </Animated.View>
  );
};

export function DatedList<Item extends { id: string; date: string }>({
  entries,
  onRefresh,
  header,
  empty,
  renderEntry,
}: {
  entries: Item[];
  onRefresh: () => void;
  header: React.ReactElement;
  empty: React.ReactElement;
  renderEntry: (item: Item) => React.ReactNode;
}) {
  const { colors } = useTheme();
  return (
    <SectionList
      contentContainerStyle={styles.list}
      ListHeaderComponentStyle={styles.header}
      sections={groupByDate(entries)}
      stickySectionHeadersEnabled
      StickyHeaderComponent={StickyDateHeader}
      renderSectionHeader={({ section }) => (
        <View accessible accessibilityRole="header" style={styles.dateHeader}>
          <T bold size={14} color={colors.teal}>
            {dateLabel(section.key)}
          </T>
          <T size={13} color={colors.teal}>
            {entryCount(section.data.length)}
          </T>
        </View>
      )}
      keyExtractor={e => e.id}
      onRefresh={onRefresh}
      refreshing={false}
      ListHeaderComponent={header}
      ListEmptyComponent={empty}
      renderItem={({ item, index }) => (
        <View
          style={[
            styles.entry,
            index > 0 && styles.divider,
            { borderColor: colors.line },
          ]}
        >
          {renderEntry(item)}
        </View>
      )}
    />
  );
}

const styles = StyleSheet.create({
  list: { ...content, gap: 0 },
  header: { marginBottom: 12 },
  stickyDate: { zIndex: 10 },
  dateHeader: {
    ...row,
    justifyContent: 'space-between',
    paddingHorizontal: 10,
    paddingVertical: 7,
    flexWrap: 'wrap',
  },
  divider: { borderTopWidth: 1 },
  entry: {
    ...row,
    alignItems: 'flex-start',
    paddingVertical: 7,
  },
});
