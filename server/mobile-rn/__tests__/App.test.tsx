import React from 'react';
import Renderer, { act } from 'react-test-renderer';
import {
  Alert,
  Animated,
  useColorScheme,
  StatusBar,
  StyleSheet,
  Text,
} from 'react-native';
import App from '../App';
import { Entries } from '../src/entries';
import { Inbox } from '../src/inbox';
import { StickyDateHeader } from '../src/DatedList';
import { BreakdownScreen } from '../src/breakdown';
import { Balances, LedgerScreen, Overview } from '../src/overview';
import { ThemeProvider } from '../src/theme';
import NativeLedger from '../specs/NativeLedger';
import { get, save } from '../src/api';
import { AccountTabs, Button, Chip, DateField, Field, T, Tag } from '../src/ui';
import { PickerProvider, usePickers } from '../src/pickers';
import BottomSheet, { BottomSheetTextInput } from '@gorhom/bottom-sheet';
import { eligible, money, month, paisa, type Account } from '../src/model';

jest.mock('@gorhom/bottom-sheet', () => ({
  __esModule: true,
  ...require('@gorhom/bottom-sheet/mock'),
}));
jest.mock('react-native-gesture-handler', () => ({
  GestureHandlerRootView: require('react-native').View,
}));
jest.mock('../specs/NativeLedger', () => ({
  __esModule: true,
  default: {
    getThemePreference: jest.fn(() => 'System'),
    setThemePreference: jest.fn(),
    request: jest.fn(),
    googleToken: jest.fn(),
    learning: jest.fn(),
    pickDate: jest.fn(),
    inboxState: jest.fn().mockResolvedValue({ waiting: 0, notice: '' }),
  },
}));
jest.mock('react-native-safe-area-context', () => ({
  SafeAreaProvider: require('react-native').View,
  SafeAreaView: require('react-native').View,
  useSafeAreaInsets: () => ({ top: 24, bottom: 12, left: 0, right: 0 }),
}));
const request = jest.mocked(NativeLedger.request);
const response = (body: unknown, status = 200) => ({
  status,
  text: body == null ? '' : JSON.stringify(body),
});
const wallet: Account = {
  id: 'wallet',
  name: 'Wallet',
  enabled: true,
  accountType: 'ASSET',
  usage: 'CREDIT_AND_DEBIT',
};

const summary = {
  income: '0',
  expenses: '-60000',
  savings: '60000',
  assets: '12500',
  liabilities: '0',
  netWorth: '12500',
  balances: [{ name: 'Wallet', net: '12500' }],
  breakdown: [{ id: 'goa', name: 'Goa', amount: '-60000' }],
};

async function selectType(
  app: Renderer.ReactTestRenderer,
  field: string,
  type: string,
) {
  await act(async () =>
    app.root
      .findAllByProps({ label: field })
      .find(n => n.props.onPress)!
      .props.onPress(),
  );
  await act(async () =>
    app.root
      .findAllByProps({ accessibilityLabel: type })
      .find(n => n.props.onPress)!
      .props.onPress(),
  );
  await act(async () => app.root.findByType(BottomSheet).props.onClose());
}

test('paisa and closing balances remain exact through the API', async () => {
  expect(paisa('92233720368547758.07')).toBe('9223372036854775807');
  expect(() => paisa('0.005')).toThrow();
  expect(() => paisa('92233720368547758.08')).toThrow();
  expect(money('123456789')).toBe('₹12,34,567.89');
  request.mockResolvedValueOnce({
    status: 200,
    text: '[{"amountInPaisa":9223372036854775807}]',
  });
  const rows = await get<{ amountInPaisa: string }[]>('/transactions');
  expect(rows[0].amountInPaisa).toBe('9223372036854775807');
  request
    .mockResolvedValueOnce(response({ token: 'csrf' }))
    .mockResolvedValueOnce(response(null, 204));
  await save('/transactions/example/edit', { original: rows[0] });
  expect(request).toHaveBeenLastCalledWith(
    'POST',
    '/transactions/example/edit',
    '{"original":{"amountInPaisa":"9223372036854775807"}}',
    'csrf',
  );
});
test('entry picker allows the original disabled account during edits', () => {
  const closed = { ...wallet, id: 'closed', enabled: false };
  expect(eligible([wallet, closed], true)).toEqual([wallet]);
  expect(eligible([wallet, closed], true, 'closed')).toEqual([wallet, closed]);
});

test('restored session starts on Entries and separates reports, balances and accounts', async () => {
  const writes: string[] = [];
  request.mockImplementation(async (method, path, body) => {
    if (method === 'POST') {
      writes.push(body);
      return response(null, 201);
    }
    if (path === '/profile')
      return response({ email: 'test@example.test', googleId: 'test' });
    if (path === '/transactions') return response([]);
    if (path.startsWith('/summary')) return response(summary);
    if (path.startsWith('/balances')) return response(summary.balances);
    if (path === '/accounts') return response([wallet]);
    if (path === '/csrf') return response({ token: 'token' });
    throw Error(path);
  });
  let app!: Renderer.ReactTestRenderer;
  await act(async () => {
    app = Renderer.create(<App />);
  });
  expect(app.root.findByType(Entries)).toBeDefined();
  const tabs = app.root
    .findAllByProps({ accessibilityRole: 'tab' })
    .filter(node => node.props.onPress);
  expect(tabs.map(node => node.props.accessibilityLabel)).toEqual([
    'Entries',
    'Overview',
    'Balances',
    'Accounts',
    'Inbox',
  ]);
  expect(tabs[0].props.accessibilityState.selected).toBe(true);
  expect(app.root.findAllByType(Overview)).toHaveLength(0);
  await pressRow(app, 'New entry');
  expect(screenText(app)).toContain('Save entry');
  await pressLabel(app, 'Back');
  await pressLabel(app, 'Overview');
  expect(
    app.root.findByType(Overview).findAllByProps({ label: 'New entry' }),
  ).toHaveLength(0);
  expect(screenText(app)).toEqual(
    expect.arrayContaining([
      'Savings',
      'Financial position',
      'Expenses by account',
    ]),
  );
  expect(app.root.findAllByType(Balances)).toHaveLength(0);
  expect(screenText(app)).not.toContain('Account balances');
  expect(screenText(app).filter(text => text === '−₹600')).toHaveLength(2);
  await pressLabel(app, 'Balances');
  const balances = app.root.findByType(Balances);
  expect(balances.findByType(AccountTabs).props.selected).toBe('Credit');
  expect(balances.findByProps({ text: 'No credit accounts.' })).toBeDefined();
  expect(balances.findAllByProps({ children: 'Savings' })).toHaveLength(0);
  const accounts = app.root
    .findAllByProps({ accessibilityLabel: 'Accounts' })
    .find(node => typeof node.props.onPress === 'function');
  await act(async () => accounts!.props.onPress());
  await act(async () =>
    app.root
      .findAllByType(Button)
      .find(b => b.props.label === 'Add account')!
      .props.onPress(),
  );
  await act(async () => app.root.findByType(Field).props.onChange('Bank'));
  await selectType(app, 'Account type', 'Asset');
  await act(async () =>
    app.root
      .findByProps({ label: 'Save account', busy: false })
      .props.onPress(),
  );
  expect(writes.map(s => JSON.parse(s))).toContainEqual({
    name: 'Bank',
    enabled: true,
    accountType: 'ASSET',
    usage: 'CREDIT_AND_DEBIT',
  });
  await act(async () => app.unmount());
});

async function openLedgerApp(data: Record<string, unknown>) {
  request.mockClear();
  request.mockImplementation(async (_, path) => {
    if (path === '/profile')
      return response({ email: 'demo@example.test', googleId: 'demo' });
    if (path.startsWith('/summary'))
      return response(
        data.summary || { ...summary, balances: data.balances || [] },
      );
    if (path.startsWith('/balances')) return response(data.balances || []);
    if (path === '/accounts') return response(data.accounts);
    if (path.startsWith('/transactions')) return response(data.entries || []);
    if (path.startsWith('/ledger?')) return response(data.ledger);
    throw Error(path);
  });
  let app!: Renderer.ReactTestRenderer;
  await act(async () => {
    app = Renderer.create(<App />);
  });
  return app;
}

async function pressLabel(app: Renderer.ReactTestRenderer, label: string) {
  const button = app.root
    .findAllByProps({ accessibilityLabel: label })
    .find(node => node.props.onPress);
  if (!button) throw Error('Missing button ' + label);
  await act(async () => button.props.onPress());
}

async function pressRow(
  app: Renderer.ReactTestRenderer,
  text: string,
  screen = app.root,
) {
  const button = screen
    .findAllByProps({ accessibilityRole: 'button' })
    .find(
      node =>
        node.props.onPress &&
        node.findAllByProps({ children: text }).length > 0,
    );
  if (!button) throw Error('Missing row ' + text);
  await act(async () => button.props.onPress());
}

function screenText(app: Renderer.ReactTestRenderer) {
  return app.root.findAllByType(T).map(node => node.props.children);
}

test('Overview and Balances share a period and closing Profile returns to the same tab', async () => {
  const app = await openLedgerApp({ balances: summary.balances });
  const selectedTab = () =>
    app.root
      .findAllByProps({ accessibilityRole: 'tab' })
      .find(
        node =>
          node.props.onPress &&
          node.props.accessibilityState.selected &&
          !node.props.accessibilityLabel.includes(','),
      )?.props.accessibilityLabel;
  await pressLabel(app, 'Overview');
  await pressRow(app, 'Lifetime');
  await pressLabel(app, 'Balances');
  const balances = app.root.findByType(Balances);
  expect(balances.findByProps({ text: 'Lifetime' }).props.active).toBe(true);
  expect(request.mock.calls.map(call => call[1])).toContain('/balances');
  await pressLabel(app, 'Debit, 1');
  await pressLabel(app, 'Open profile');
  expect(screenText(app)).toContain('Profile');
  expect(screenText(app)).toContain('Appearance');
  expect(
    app.root.findAllByProps({ accessibilityLabel: 'Open profile' }),
  ).toHaveLength(0);
  await pressLabel(app, 'Back');
  expect(selectedTab()).toBe('Balances');
  expect(balances.findByType(AccountTabs).props.selected).toBe('Debit');
  await pressLabel(app, 'Overview');
  expect(
    app.root.findByType(Overview).findByProps({ text: 'Lifetime' }).props
      .active,
  ).toBe(true);
  await act(async () => app.unmount());
});

test('Profile follows the phone, saves overrides and restores the saved theme on launch', async () => {
  const scheme = jest.mocked(useColorScheme).mockReturnValue('dark');
  const app = await openLedgerApp({});
  await pressLabel(app, 'Balances');
  const statusBar = () => app.root.findByType(StatusBar).props.barStyle;
  const headingColor = () =>
    StyleSheet.flatten(
      app.root
        .findAllByType(Text)
        .find(node => node.props.children === 'Account balances')!.props.style,
    ).color;
  expect(statusBar()).toBe('light-content');
  const darkText = headingColor();
  await pressLabel(app, 'Open profile');
  expect(app.root.findByProps({ text: 'System' }).props.active).toBe(true);
  await pressRow(app, 'Light');
  expect(NativeLedger.setThemePreference).toHaveBeenLastCalledWith('Light');
  expect(statusBar()).toBe('dark-content');
  expect(headingColor()).not.toBe(darkText);
  await pressRow(app, 'System');
  expect(NativeLedger.setThemePreference).toHaveBeenLastCalledWith('System');
  expect(headingColor()).toBe(darkText);
  scheme.mockReturnValue('light');
  await act(async () => app.update(<App />));
  expect(statusBar()).toBe('dark-content');
  await pressRow(app, 'Dark');
  expect(NativeLedger.setThemePreference).toHaveBeenLastCalledWith('Dark');
  expect(headingColor()).toBe(darkText);
  await act(async () => app.unmount());

  jest.mocked(NativeLedger.getThemePreference).mockReturnValueOnce('Dark');
  const reopened = await openLedgerApp({});
  expect(reopened.root.findByType(StatusBar).props.barStyle).toBe(
    'light-content',
  );
  await pressLabel(reopened, 'Open profile');
  expect(reopened.root.findByProps({ text: 'Dark' }).props.active).toBe(true);
  await act(async () => reopened.unmount());
});

test('account history groups both sides by date and keeps full descriptions and totals', async () => {
  const description =
    'Dinner with friends after the show, including the shared taxi home.';
  const credit = {
    id: 'one',
    date: '2026-12-12',
    otherAccount: 'Food',
    description,
    creditInPaisa: '45000',
    debitInPaisa: null,
  };
  const app = await openLedgerApp({
    accounts: [wallet],
    ledger: {
      account: wallet,
      debit: '8500',
      credit: '46000',
      net: '-37500',
      entries: [
        credit,
        {
          ...credit,
          id: 'two',
          otherAccount: 'Bank',
          description: '',
          creditInPaisa: null,
          debitInPaisa: '8500',
        },
        {
          ...credit,
          id: 'three',
          date: '2026-12-11',
          description: '',
          creditInPaisa: '1000',
        },
      ],
    },
  });
  await pressLabel(app, 'Accounts');
  await pressRow(app, 'Wallet');
  const ledger = app.root.findByType(LedgerScreen);
  expect(ledger.findByProps({ label: 'Filter totals' })).toBeDefined();
  const text = ledger.findAllByType(T).map(node => node.props.children);
  expect(text).toContain('Net balance');
  expect(text.slice(text.indexOf('Transaction history') + 1)).toEqual([
    '12 Dec 2026',
    '2 entries',
    '₹450.00',
    'Credit',
    'Food',
    description,
    '₹85.00',
    'Debit',
    'Bank',
    '11 Dec 2026',
    '1 entry',
    '₹10.00',
    'Credit',
    'Food',
  ]);
  await act(async () => app.unmount());
});

test('Balances sorts by displayed amounts and opens the selected balance with its date range', async () => {
  const app = await openLedgerApp({
    balances: [
      { name: 'Card', net: '-10000' },
      { name: 'Loan', net: '-500000' },
      { name: 'Wallet', net: '10000' },
      { name: 'Old card', net: '0' },
    ],
  });
  await pressLabel(app, 'Balances');
  const amounts = () => {
    const labels = screenText(app);
    return labels
      .slice(labels.indexOf('Account balances') + 1)
      .filter(value => typeof value === 'string' && value.startsWith('₹'));
  };
  expect(amounts()).toEqual(['₹100', '₹5,000']);
  await pressLabel(app, 'Sort accounts');
  await pressLabel(app, 'Highest balance');
  await act(async () => app.root.findByType(BottomSheet).props.onClose());
  expect(amounts()).toEqual(['₹5,000', '₹100']);
  await pressLabel(app, 'Sort accounts');
  await pressLabel(app, 'Lowest balance');
  await act(async () => app.root.findByType(BottomSheet).props.onClose());
  expect(amounts()).toEqual(['₹100', '₹5,000']);
  await pressLabel(app, 'Settled, 1');
  expect(amounts()).toEqual(['₹0']);
  await pressLabel(app, 'Debit, 1');
  expect(amounts()).toEqual(['₹100']);
  await pressLabel(app, 'Credit, 2');
  await pressRow(app, 'Loan');
  const { start, end } = month();
  expect(request.mock.calls.map(call => call[1])).toContain(
    `/ledger?account=Loan&start=${start}&end=${end}&filterHistory=true`,
  );
  await act(async () => app.unmount());
});

test('Accounts combines search results, shows status and restores Disabled after clearing', async () => {
  const app = await openLedgerApp({
    accounts: [
      wallet,
      { ...wallet, id: 'old', name: 'Old Wallet', enabled: false },
    ],
  });
  await pressLabel(app, 'Accounts');
  expect(app.root.findByType(AccountTabs).props.selected).toBe('All');
  expect(screenText(app)).toEqual(
    expect.arrayContaining(['Wallet', 'Old Wallet']),
  );
  await pressLabel(app, 'Enabled, 1');
  expect(screenText(app)).toContain('Wallet');
  expect(screenText(app)).not.toContain('Old Wallet');
  await pressLabel(app, 'Disabled, 1');
  expect(screenText(app)).toContain('Old Wallet');
  expect(screenText(app)).not.toContain('Wallet');
  const search = (text: string) =>
    act(async () => {
      app.root
        .findByProps({ accessibilityLabel: 'Search accounts' })
        .props.onChangeText(text);
    });
  await search(' WALLET ');
  expect(screenText(app)).toEqual(
    expect.arrayContaining(['Wallet', 'Old Wallet']),
  );
  expect(
    app.root.findAllByProps({ accessibilityLabel: 'Disabled, 1' }),
  ).toHaveLength(0);
  expect(app.root.findAllByType(Tag).map(tag => tag.props.text)).toEqual([
    'Enabled',
    'Disabled',
  ]);
  await search('nothing');
  expect(screenText(app)).toContain('No matching accounts.');
  await pressLabel(app, 'Clear search');
  expect(screenText(app)).toContain('Old Wallet');
  expect(screenText(app)).not.toContain('Wallet');
  await pressLabel(app, 'Edit Old Wallet');
  expect(screenText(app)).toContain('Edit account');
  await pressLabel(app, 'Back');
  await pressRow(app, 'Old Wallet');
  expect(request.mock.calls.map(call => call[1])).toContain(
    '/ledger?account=Old%20Wallet&filterHistory=false',
  );
  await act(async () => app.unmount());
});

test('date headers flatten at the pin point and round again on the way back', async () => {
  const scroll = new Animated.Value(0);
  const onLayout = jest.fn();
  let header!: Renderer.ReactTestRenderer;
  await act(async () => {
    header = Renderer.create(
      <ThemeProvider>
        <StickyDateHeader
          scrollAnimatedValue={scroll}
          nextHeaderLayoutY={300}
          onLayout={onLayout}
          inverted={false}
          scrollViewHeight={600}
        />
      </ThemeProvider>,
    );
  });
  const view = () => header.root.findByType(Animated.View);
  const style = () => StyleSheet.flatten(view().props.style);
  await act(async () =>
    view().props.onLayout({ nativeEvent: { layout: { y: 100, height: 32 } } }),
  );
  expect(onLayout).toHaveBeenCalledTimes(1);
  const timing = jest.spyOn(Animated, 'timing');
  await act(async () => scroll.setValue(99));
  expect(style().borderRadius.toJSON()).toBe(9);
  await act(async () => scroll.setValue(100));
  await act(async () => scroll.setValue(285));
  expect(style().transform[0].translateY.toJSON()).toBe(168);
  await act(async () => scroll.setValue(95));
  expect(style().transform[0].translateY.toJSON()).toBe(0);
  const transitions = timing.mock.calls.map(([, config]) => config);
  timing.mockRestore();
  expect(transitions).toMatchObject([
    { toValue: 0, duration: 150, useNativeDriver: true },
    { toValue: 9, duration: 150, useNativeDriver: true },
  ]);
  await act(async () => header.unmount());
  expect(scroll.hasListeners()).toBe(false);
});

test('Entries groups by date and shows credit → debit with descriptions and actions', async () => {
  const description =
    'Dinner with friends after the show, including the shared taxi home.';
  const food = { ...wallet, name: 'Food', id: 'food' };
  const entry = {
    id: 'one',
    amountInPaisa: '45000',
    date: '2026-12-12',
    description,
    creditAccountId: wallet.id,
    creditAccountName: wallet.name,
    debitAccountId: food.id,
    debitAccountName: food.name,
  };
  const app = await openLedgerApp({
    accounts: [wallet, food],
    entries: [
      entry,
      { ...entry, id: 'two', amountInPaisa: '8500', description: '' },
      {
        ...entry,
        id: 'three',
        date: '2026-12-11',
        amountInPaisa: '60000',
        description: '',
      },
    ],
  });
  await pressLabel(app, 'Entries');
  const rows = app.root
    .findByType(Entries)
    .findAllByType(T)
    .map(node => node.props.children)
    .filter(
      value =>
        typeof value === 'string' &&
        (value.endsWith('Dec 2026') ||
          value.startsWith('₹') ||
          value.includes('→')),
    );
  expect(rows).toEqual([
    '12 Dec 2026',
    '₹450.00',
    'Wallet → Food',
    '₹85.00',
    'Wallet → Food',
    '11 Dec 2026',
    '₹600.00',
    'Wallet → Food',
  ]);
  expect(screenText(app)).toEqual(
    expect.arrayContaining(['3 entries', '2 entries', '1 entry', description]),
  );
  await pressRow(app, description);
  expect(screenText(app)).toContain('Edit entry');
  expect(
    app.root.findByProps({ label: 'Description (optional)' }).props.value,
  ).toBe(description);
  await pressLabel(app, 'Back');
  await pressLabel(app, 'Entry actions');
  expect(screenText(app)).toEqual(
    expect.arrayContaining(['Edit entry', 'Delete entry']),
  );
  await act(async () => app.unmount());
});

function PickerControls({
  select,
  apply,
}: {
  select: (id: string) => void;
  apply: (r: object) => void;
}) {
  const { chooseOption, chooseRange } = usePickers();
  return (
    <>
      <Button
        label="Accounts"
        onPress={() =>
          chooseOption(
            'Credit account',
            [
              { id: 'bank', label: 'Bank' },
              { id: 'cash', label: 'Cash' },
            ],
            select,
            'bank',
            true,
          )
        }
      />
      <Button
        label="Range"
        onPress={() => chooseRange({ start: '2026-12-01' }, apply, true)}
      />
    </>
  );
}
test('Account search selects the filtered account and a swipe cancels the date draft', async () => {
  const select = jest.fn(),
    apply = jest.fn();
  let screen!: Renderer.ReactTestRenderer;
  await act(async () => {
    screen = Renderer.create(
      <ThemeProvider>
        <PickerProvider>
          <PickerControls select={select} apply={apply} />
        </PickerProvider>
      </ThemeProvider>,
    );
  });
  const press = async (label: string) =>
    act(async () => screen.root.findByProps({ label }).props.onPress());
  const dismiss = async () =>
    act(async () => screen.root.findByType(BottomSheet).props.onClose());
  await press('Accounts');
  await act(async () =>
    screen.root.findByType(BottomSheetTextInput).props.onChangeText('ash'),
  );
  await act(async () =>
    screen.root
      .findAllByProps({ accessibilityLabel: 'Cash' })
      .find(n => n.props.onPress)!
      .props.onPress(),
  );
  await dismiss();
  expect(select).toHaveBeenCalledWith('cash');
  await press('Range');
  await act(async () =>
    screen.root.findAllByType(DateField)[1].props.set('2026-12-04'),
  );
  await dismiss();
  expect(apply).not.toHaveBeenCalled();
  await press('Range');
  await press('Apply dates');
  expect(screen.root.findByProps({ text: 'Choose both dates.' })).toBeDefined();
  await press('Clear dates');
  await dismiss();
  expect(apply).toHaveBeenCalledWith({});
  await act(async () => screen.unmount());
});

test('Inbox separates debit and credit mappings and keeps edit and forget actions', async () => {
  const accounts = [
    wallet,
    { ...wallet, id: 'food', name: 'Dining', usage: 'DEBIT_ONLY' },
    { ...wallet, id: 'bank', name: 'Bank', usage: 'CREDIT_ONLY' },
  ];
  const source = {
    id: 's',
    label: 'Card 1234',
    kind: 'SOURCE',
    accountId: 'bank',
  };
  const merchant = {
    id: 'm',
    label: 'Cafe',
    kind: 'MERCHANT',
    accountId: 'food',
  };
  const app = await openLedgerApp({ accounts });
  const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
  let mappings = [source, merchant];
  const writes: string[] = [];
  request.mockImplementation(async (method, path, body) => {
    if (path === '/accounts') return response(accounts);
    if (path === '/inbox') return response({ drafts: [], mappings });
    if (path === '/csrf') return response({ token: 'token' });
    if (method === 'POST') {
      writes.push(path + ' ' + body);
      return response(null, 204);
    }
    throw Error(path);
  });
  try {
    await pressLabel(app, 'Inbox');
    await pressRow(app, 'Mappings');
    const mappingTabs = () =>
      app.root.findByType(Inbox).findByType(AccountTabs).props;
    expect(mappingTabs().tabs).toEqual([
      { label: 'Debit', count: 1 },
      { label: 'Credit', count: 1 },
    ]);
    expect(mappingTabs().selected).toBe('Debit');
    expect(screenText(app)).toContain('Cafe');
    expect(screenText(app)).not.toContain('Card 1234');
    await pressLabel(app, 'Change mapping for Cafe, Dining');
    const choices = () =>
      app.root
        .findAllByProps({ accessibilityRole: 'radio' })
        .filter(node => node.props.onPress)
        .map(node => node.props.accessibilityLabel);
    expect(choices()).toContain('Dining');
    expect(choices()).not.toContain('Bank');
    await pressLabel(app, 'Wallet');
    mappings = [source, { ...merchant, accountId: 'wallet' }];
    await act(async () => app.root.findByType(BottomSheet).props.onClose());
    expect(writes).toEqual(['/mappings/m {"accountId":"wallet"}']);
    await pressLabel(app, 'Credit, 1');
    expect(screenText(app)).not.toContain('Cafe');
    await pressLabel(app, 'Change mapping for Card 1234, Bank');
    expect(choices()).toContain('Bank');
    expect(choices()).not.toContain('Dining');
    await act(async () => app.root.findByType(BottomSheet).props.onClose());
    await pressLabel(app, 'Forget mapping for Card 1234');
    expect(writes).toHaveLength(1);
    mappings = [{ ...merchant, accountId: 'wallet' }];
    const confirm = alert.mock.calls[0][2]!.find(
      button => button.text === 'Forget',
    )!;
    await act(async () => confirm.onPress!());
    expect(writes[1]).toBe('/mappings/s {"accountId":null}');
    expect(mappingTabs().tabs[1].count).toBe(0);
    expect(screenText(app)).toContain('No credit mappings');
    await pressLabel(app, 'Debit, 1');
    expect(
      app.root.findAllByProps({
        accessibilityLabel: 'Change mapping for Cafe, Wallet',
      }).length,
    ).toBeGreaterThan(0);
  } finally {
    alert.mockRestore();
    await act(async () => app.unmount());
  }
});

test('a queued share stays visible while the inbox is offline', async () => {
  request.mockClear();
  const inbox = jest.mocked(NativeLedger.inboxState);
  inbox.mockResolvedValueOnce({ waiting: 1, notice: 'Expense queued' });
  inbox.mockResolvedValueOnce({ waiting: 1, notice: '' });
  request.mockImplementation(async (method, path) => {
    if (path === '/profile')
      return response({ email: 'test@example.test', googleId: 'test' });
    if (path === '/inbox') throw Error('Offline');
    if (path === '/transactions') return response([]);
    if (path.startsWith('/summary')) return response(summary);
    return response([]);
  });
  let app!: Renderer.ReactTestRenderer;
  await act(async () => {
    app = Renderer.create(<App />);
  });
  const messages = app.root
    .findAllByType(T)
    .map(text => React.Children.toArray(text.props.children).join(''));
  expect(messages).toContain('1 on device · will sync automatically');
  expect(
    app.root.findAllByProps({ accessibilityLabel: 'Live SMS detection' }),
  ).toHaveLength(0);
  expect(request.mock.calls.some(([method]) => method === 'POST')).toBe(false);
  await act(async () => app.unmount());
});

test.each([12550, null])(
  'shared alert with amount %s requires approval',
  async amount => {
    const writes: string[] = [];
    const draft = {
      id: 'alert',
      date: '2026-12-01',
      amountInPaisa: amount,
      readyForReview: true,
      creditAccountId: wallet.id,
      debitAccountId: 'dining',
      source: 'Example card •1234',
      merchant: 'Cafe',
      duplicate: false,
    };
    jest.mocked(NativeLedger.inboxState).mockResolvedValueOnce({
      waiting: 0,
      notice: 'Expense queued',
    });
    request.mockImplementation(async (method, path, body) => {
      if (method === 'POST') {
        writes.push(path);
        expect(JSON.parse(body)).toMatchObject({
          remember: true,
          entry: {
            amountInPaisa: '12550',
            creditAccountId: wallet.id,
            debitAccountId: 'dining',
            description: 'Cafe',
          },
        });
        return response(null, 200);
      }
      if (path === '/inbox')
        return response({ drafts: writes.length ? [] : [draft], mappings: [] });
      if (path === '/accounts')
        return response([wallet, { ...wallet, id: 'dining', name: 'Dining' }]);
      if (path === '/profile')
        return response({ email: 'test@example.test', googleId: 'test' });
      if (path === '/transactions') return response([]);
      if (path.startsWith('/summary')) return response(summary);
      if (path === '/csrf') return response({ token: 'csrf' });
      throw Error(path);
    });
    let app!: Renderer.ReactTestRenderer;
    await act(async () => {
      app = Renderer.create(<App />);
    });
    const press = (label: string) =>
      app.root
        .findAllByType(Button)
        .find(b => b.props.label === label)!
        .props.onPress();
    await act(async () => press('Review'));
    expect(writes).toEqual([]);
    const field = app.root.findAllByType(Field)[0];
    expect(field.props.value).toEqual(amount ? '125.50' : '');
    if (!amount) await act(async () => field.props.onChange('125.50'));
    await act(async () => press('Approve expense'));
    expect(writes).toEqual(['/inbox/alert/approve']);
    await act(async () => app.unmount());
  },
);

test('AI learning shows scores, trains and corrects locally without a ledger write', async () => {
  request.mockClear();
  jest
    .mocked(NativeLedger.inboxState)
    .mockResolvedValueOnce({ waiting: 0, notice: 'Expense queued' });
  request.mockImplementation(async (method, path) => {
    if (path === '/profile')
      return response({ email: 'test@example.test', googleId: 'test' });
    if (path === '/inbox') return response({ drafts: [], mappings: [] });
    if (path === '/transactions') return response([]);
    if (path.startsWith('/summary')) return response(summary);
    return response([]);
  });
  const example = {
    id: 'row',
    pattern: 'card … #',
    time: 123456789,
    count: 1,
    firstScore: 0.18,
    score: 0.18,
    version: 0,
    pending: true,
    expense: true,
  };
  const metrics = {
    found: 4,
    missed: 2,
    falseAlarms: 1,
    other: 10,
    otpCount: 4,
    otpErrors: 0,
  };
  const state = {
    active: 0,
    paused: false,
    batchSize: 10,
    pending: 1,
    examples: [example],
    history: [] as object[],
    shares: 1,
    test: metrics,
    seedExpenses: 12,
    seedOthers: 17,
  };
  const learn = jest.mocked(NativeLedger.learning);
  learn.mockImplementation(async (_owner, action) => {
    if (action === 'test') return JSON.stringify({ score: 0.93 });
    if (action === 'train') {
      state.active = 1;
      state.pending = 0;
      state.history = [
        { time: 123456789, accepted: true, version: 1, formats: 1, metrics },
      ];
    }
    if (action === 'pause') state.paused = true;
    if (action === 'other') example.expense = false;
    return JSON.stringify(state);
  });
  let app!: Renderer.ReactTestRenderer;
  await act(async () => {
    app = Renderer.create(<App />);
  });
  const press = async (label: string) => {
    await act(async () => {
      const control =
        app.root.findAllByType(Button).find(b => b.props.label === label) ??
        app.root.findAllByType(Chip).find(b => b.props.text === label);
      if (!control) throw new Error('Missing control ' + label);
      control.props.onPress();
    });
  };
  const messages = () =>
    app.root
      .findAllByType(T)
      .map(t => React.Children.toArray(t.props.children).join(''));
  try {
    await press('AI learning');
    expect(learn).toHaveBeenCalledWith('test', 'status', '');
    expect(messages()).toContain(
      'Recognized 0 of 1 expense formats the first time they appeared.',
    );
    await press('Train now');
    await press('History');
    expect(messages()).toContain('Active');
    await press('Review');
    await press('Mark as other');
    expect(learn).toHaveBeenCalledWith('test', 'other', 'row');
    await press('Pause');
    expect(messages()).toContain('v1 · Paused');
    await press('Test SMS');
    await act(async () => {
      app.root
        .findByProps({ accessibilityLabel: 'SMS to test' })
        .props.onChangeText('Test expense');
    });
    await press('Predict');
    expect(messages()).toContain('Expense · 93% expense score');
    expect(learn).toHaveBeenCalledWith('test', 'test', 'Test expense');
    expect(request.mock.calls.some(([method]) => method === 'POST')).toBe(
      false,
    );
  } finally {
    await act(async () => app.unmount());
  }
});

test('setup blocks navigation, saves partial progress and unlocks after the disabled account', async () => {
  const pending = [
    { ...wallet, accountType: null },
    { id: 'goa', name: 'Goa', enabled: false, accountType: null },
  ];
  const writes: unknown[] = [];
  request.mockClear();
  request.mockImplementation(async (method, path, body) => {
    if (path === '/profile')
      return response({
        googleId: 'user',
        email: 'test@example.test',
        setupRequired: pending.length > 0,
      });
    if (path === '/csrf') return response({ token: 'csrf' });
    if (path === '/account-setup') {
      if (method === 'POST') {
        writes.push(JSON.parse(body));
        pending.shift();
      }
      return response({ total: 2, remaining: [...pending] });
    }
    if (path === '/transactions') return response([]);
    if (path.startsWith('/summary')) return response(summary);
    throw Error(path);
  });
  let app!: Renderer.ReactTestRenderer;
  await act(async () => {
    app = Renderer.create(<App />);
  });
  const saveProgress = async () =>
    act(async () =>
      app.root.findByProps({ label: 'Save progress' }).props.onPress(),
    );
  await selectType(app, 'Wallet', 'Asset');
  await saveProgress();
  expect(
    request.mock.calls.some(
      ([, path]) => path.startsWith('/summary') || path === '/transactions',
    ),
  ).toBe(false);
  await act(async () => app.unmount());
  await act(async () => {
    app = Renderer.create(<App />);
  });
  await selectType(app, 'Goa (disabled)', 'Expense');
  await saveProgress();
  expect(writes).toEqual([
    [{ id: 'wallet', accountType: 'ASSET' }],
    [{ id: 'goa', accountType: 'EXPENSE' }],
  ]);
  expect(app.root.findByType(Entries)).toBeDefined();
  expect(request.mock.calls.map(call => call[1])).toContain('/transactions');
  await act(async () => app.unmount());
});

test('a type correction requires confirmation and sends the previous type', async () => {
  const writes: unknown[] = [];
  const dialog = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
  request.mockImplementation(async (method, path, body) => {
    if (method === 'POST') {
      writes.push(JSON.parse(body));
      return response(null, 204);
    }
    if (path === '/profile')
      return response({ googleId: 'user', email: 'test@example.test' });
    if (path === '/csrf') return response({ token: 'csrf' });
    if (path === '/accounts') return response([wallet]);
    if (path === '/transactions') return response([]);
    if (path.startsWith('/summary')) return response(summary);
    throw Error(path);
  });
  let app!: Renderer.ReactTestRenderer;
  await act(async () => {
    app = Renderer.create(<App />);
  });
  const press = async (label: string) =>
    act(async () =>
      app.root
        .findAllByProps({ accessibilityLabel: label })
        .find(n => n.props.onPress)!
        .props.onPress(),
    );
  await press('Accounts');
  await press('Edit Wallet');
  await selectType(app, 'Account type', 'Expense');
  const review = async () =>
    act(async () =>
      app.root
        .findByProps({ label: 'Save account', busy: false })
        .props.onPress(),
    );
  await review();
  expect(dialog.mock.calls[0][1]).toContain('Wallet from Asset to Expense');
  expect(dialog.mock.calls[0][2]?.[0].text).toBe('Cancel');
  expect(writes).toHaveLength(0);
  await review();
  await act(async () => {
    dialog.mock.calls[1][2]?.[1].onPress?.();
  });
  expect(writes).toEqual([
    {
      enabled: true,
      usage: 'CREDIT_AND_DEBIT',
      accountType: 'EXPENSE',
      previousType: 'ASSET',
    },
  ]);
  dialog.mockRestore();
  await act(async () => app.unmount());
});

const reportAccounts = [
  wallet,
  {
    ...wallet,
    id: 'family',
    name: 'Family',
    accountType: 'EXPENSE',
    enabled: false,
  },
  { ...wallet, id: 'salary', name: 'Salary', accountType: 'INCOME' },
  { ...wallet, id: 'card', name: 'Card', accountType: 'LIABILITY' },
  { ...wallet, id: 'opening', name: 'Opening', accountType: 'EQUITY' },
];

const reportFixture = {
  accounts: reportAccounts,
  summary: {
    ...summary,
    income: '100000',
    expenses: '37550',
    assets: '250000',
    liabilities: '42550',
    netWorth: '207450',
    savings: '62450',
    balances: [
      { name: 'Wallet', net: '250000' },
      { name: 'Card', net: '-42550' },
      { name: 'Family', net: '37550' },
      { name: 'Opening', net: '-145000' },
      { name: 'Salary', net: '-100000' },
    ],
    breakdown: [{ id: 'family', name: 'Family', amount: '37550' }],
  },
  entries: [
    {
      creditAccountId: 'salary',
      debitAccountId: 'wallet',
      amountInPaisa: '110000',
    },
    {
      creditAccountId: 'wallet',
      debitAccountId: 'salary',
      amountInPaisa: '10000',
    },
    {
      creditAccountId: 'card',
      debitAccountId: 'family',
      amountInPaisa: '42550',
    },
    {
      creditAccountId: 'family',
      debitAccountId: 'wallet',
      amountInPaisa: '5000',
    },
  ],
};

async function openReportApp(data: {
  entries: object[];
  accounts: object[];
  summary: object;
}) {
  const entries = data.entries.map((entry, index) => ({
    id: String(index),
    date: '2026-12-10',
    ...entry,
  }));
  const app = await openLedgerApp({ ...data, entries });
  await pressLabel(app, 'Overview');
  request.mockClear();
  return app;
}

function visibleBreakdown(app: Renderer.ReactTestRenderer) {
  return app.root
    .findByType(BreakdownScreen)
    .findAllByType(T)
    .map(node => node.props.children);
}

test('Overview expense accounts open the same dated ledger as Balances', async () => {
  const app = await openLedgerApp({
    summary,
    balances: [{ name: 'Goa', net: '-60000' }],
  });
  await pressLabel(app, 'Overview');
  await pressRow(app, 'Goa', app.root.findByType(Overview));
  const page = app.root.findByType(LedgerScreen).props.page;
  expect(page).toEqual({
    kind: 'ledger',
    name: 'Goa',
    range: month(),
    fromDashboard: true,
  });
  expect(app.root.findAllByType(BreakdownScreen)).toHaveLength(0);
  await pressLabel(app, 'Back');
  await pressLabel(app, 'Balances');
  await pressRow(app, 'Goa', app.root.findByType(Balances));
  expect(app.root.findByType(LedgerScreen).props.page).toEqual(page);
  await pressLabel(app, 'Back');
  await pressLabel(app, 'Overview');
  const overview = app.root.findByType(Overview);
  await pressRow(app, 'Lifetime', overview);
  await pressRow(app, 'Goa', overview);
  expect(request.mock.calls.map(call => call[1])).toContain(
    '/ledger?account=Goa&filterHistory=true',
  );
  await act(async () => app.unmount());
});

test('income and expenses explain both directions and drill into the selected period', async () => {
  const app = await openReportApp(reportFixture);
  const { start, end } = month();
  await pressRow(app, 'Income');
  expect(visibleBreakdown(app)).toEqual(
    expect.arrayContaining([
      'Salary',
      '₹1,000',
      '₹1,100 credited − ₹100 debited',
    ]),
  );
  expect(visibleBreakdown(app)).not.toContain('Family');
  await pressLabel(app, 'Back');
  await pressRow(app, 'Expenses');
  expect(visibleBreakdown(app)).toEqual(
    expect.arrayContaining([
      'Family',
      '₹375.50',
      '₹425.50 debited − ₹50 credited',
    ]),
  );
  await pressRow(app, 'Family', app.root.findByType(BreakdownScreen));
  expect(request.mock.calls.map(call => call[1])).toEqual(
    expect.arrayContaining([
      '/transactions?start=' + start + '&end=' + end,
      '/ledger?account=Family&start=' +
        start +
        '&end=' +
        end +
        '&filterHistory=true',
    ]),
  );
  await pressLabel(app, 'Back');
  expect(visibleBreakdown(app)).toContain('Family');
  await pressLabel(app, 'Back');
  expect(app.root.findAllByType(BreakdownScreen)).toHaveLength(0);
  expect(request.mock.calls.every(call => call[0] === 'GET')).toBe(true);
  await act(async () => app.unmount());
});

test('asset, liability and net worth screens use closing balances through the end date', async () => {
  const app = await openReportApp(reportFixture);
  await pressRow(app, 'Assets');
  expect(visibleBreakdown(app)).toEqual(
    expect.arrayContaining(['Wallet', '₹2,500']),
  );
  expect(visibleBreakdown(app)).not.toContain('Card');
  await pressLabel(app, 'Back');
  await pressRow(app, 'Liabilities');
  expect(visibleBreakdown(app)).toEqual(
    expect.arrayContaining(['Card', '₹425.50']),
  );
  expect(visibleBreakdown(app)).not.toContain('Wallet');
  await pressLabel(app, 'Back');
  await pressRow(app, 'Net worth');
  const text = visibleBreakdown(app);
  expect(text).toEqual(
    expect.arrayContaining(['₹2,074.50', '₹2,500 − ₹425.50', 'Wallet', 'Card']),
  );
  expect(text).not.toContain('Opening');
  expect(text).not.toContain('Salary');
  await pressRow(app, 'Card', app.root.findByType(BreakdownScreen));
  const paths = request.mock.calls.map(call => call[1]);
  expect(paths).toContain(
    '/ledger?account=Card&end=' + month().end + '&filterHistory=true',
  );
  expect(paths.some(path => path.startsWith('/transactions'))).toBe(false);
  await act(async () => app.unmount());
});

test('lifetime refunds stay negative and exact for amounts above the safe integer limit', async () => {
  const app = await openReportApp({
    ...reportFixture,
    summary: { ...reportFixture.summary, expenses: '-60125' },
    entries: [
      {
        creditAccountId: 'family',
        debitAccountId: 'wallet',
        amountInPaisa: '9007199254740993',
      },
      {
        creditAccountId: 'wallet',
        debitAccountId: 'family',
        amountInPaisa: '9007199254680868',
      },
    ],
  });
  await pressRow(app, 'Lifetime');
  await pressRow(app, 'Expenses');
  expect(visibleBreakdown(app)).toEqual(
    expect.arrayContaining(['All dates', 'Family', '−₹601.25']),
  );
  expect(request.mock.calls.map(call => call[1])).toContain('/transactions');
  await act(async () => app.unmount());
});

test('inconsistent totals offer a refresh instead of a misleading breakdown', async () => {
  const app = await openReportApp({ ...reportFixture, entries: [] });
  await pressRow(app, 'Expenses');
  expect(visibleBreakdown(app)).not.toContain('Family');
  await pressRow(app, 'Refresh Overview');
  expect(app.root.findAllByType(BreakdownScreen)).toHaveLength(0);
  await act(async () => app.unmount());
});

test('empty accounts and no activity do not invent a contribution', async () => {
  const app = await openReportApp({
    accounts: [],
    entries: [],
    summary: {
      income: '0',
      expenses: '0',
      savings: '0',
      assets: '0',
      liabilities: '0',
      netWorth: '0',
      balances: [],
      breakdown: [],
    },
  });
  await pressRow(app, 'Income');
  expect(visibleBreakdown(app)).toContain('No entries in this period.');
  await pressLabel(app, 'Back');
  await pressRow(app, 'Net worth');
  expect(
    visibleBreakdown(app).filter(text => text === 'No accounts in this group.'),
  ).toHaveLength(2);
  await act(async () => app.unmount());
});

test('both expense lists show highest net spending first and refunds last', async () => {
  const breakdown = [
    { id: 'trip', name: 'Trip', amount: '950' },
    { id: 'refund', name: 'Refunds', amount: '-5000' },
    { id: 'even', name: 'Even', amount: '0' },
    { id: 'food', name: 'Food', amount: '950' },
    { id: 'bills', name: 'Bills', amount: '1001' },
  ];
  const accounts = breakdown.map(({ id, name }) => ({
    ...wallet,
    id,
    name,
    accountType: 'EXPENSE',
  }));
  const entries = breakdown
    .map(({ id, amount }) => ({
      creditAccountId: amount.startsWith('-') ? id : wallet.id,
      debitAccountId: amount.startsWith('-') ? wallet.id : id,
      amountInPaisa: amount.replace('-', ''),
    }))
    .filter(entry => entry.amountInPaisa !== '0');
  const app = await openReportApp({
    accounts: [wallet, ...accounts],
    summary: { ...summary, expenses: '-2099', breakdown },
    entries,
  });
  const names = breakdown.map(item => item.name);
  const accountNames = (text: unknown[]) =>
    text.filter(value => names.includes(String(value)));
  expect(accountNames(screenText(app))).toEqual([
    'Bills',
    'Food',
    'Trip',
    'Even',
    'Refunds',
  ]);
  await pressRow(app, 'Expenses');
  expect(accountNames(visibleBreakdown(app))).toEqual([
    'Bills',
    'Food',
    'Trip',
    'Refunds',
  ]);
  expect(visibleBreakdown(app)).toContain('−₹20.99');
  await act(async () => app.unmount());
});
