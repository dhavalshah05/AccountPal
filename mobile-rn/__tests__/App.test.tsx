import React from 'react';
import Renderer, { act } from 'react-test-renderer';
import App from '../App';
import NativeLedger from '../specs/NativeLedger';
import { get, save } from '../src/api';
import { Button, DateField, Field, T } from '../src/ui';
import { PickerProvider, usePickers } from '../src/pickers';
import BottomSheet, { BottomSheetTextInput } from '@gorhom/bottom-sheet';
import { eligible, money, paisa, type Account } from '../src/model';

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
    request: jest.fn(),
    googleToken: jest.fn(),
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
  usage: 'CREDIT_AND_DEBIT',
};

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

test('restored session opens Overview, navigates to Accounts and creates an account', async () => {
  const writes: string[] = [];
  request.mockImplementation(async (method, path, body) => {
    if (method === 'POST') {
      writes.push(body);
      return response(null, 201);
    }
    if (path === '/profile')
      return response({ email: 'test@example.test', googleId: 'test' });
    if (path.startsWith('/balances'))
      return response([{ name: 'Wallet', net: '12500' }]);
    if (path === '/accounts') return response([wallet]);
    if (path === '/csrf') return response({ token: 'token' });
    throw Error(path);
  });
  let app!: Renderer.ReactTestRenderer;
  await act(async () => {
    app = Renderer.create(<App />);
  });
  expect(
    app.root
      .findAllByType(T)
      .some(item => item.props.children === 'Closing balances'),
  ).toBe(true);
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
  await act(async () =>
    app.root
      .findByProps({ label: 'Save account', busy: false })
      .props.onPress(),
  );
  expect(writes.map(s => JSON.parse(s))).toContainEqual({
    name: 'Bank',
    enabled: true,
    usage: 'CREDIT_AND_DEBIT',
  });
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
      <PickerProvider>
        <PickerControls select={select} apply={apply} />
      </PickerProvider>,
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

test('a queued share stays visible while the inbox is offline', async () => {
  request.mockClear();
  const inbox = jest.mocked(NativeLedger.inboxState);
  inbox.mockResolvedValueOnce({ waiting: 1, notice: 'Expense queued' });
  inbox.mockResolvedValueOnce({ waiting: 1, notice: '' });
  request.mockImplementation(async (method, path) => {
    if (path === '/profile')
      return response({ email: 'test@example.test', googleId: 'test' });
    if (path === '/inbox') throw Error('Offline');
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

test('shared alert opens Inbox and needs explicit approval before posting', async () => {
  const writes: string[] = [];
  const draft = {
    id: 'alert',
    date: '2026-12-01',
    amountInPaisa: 12550,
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
    if (path.startsWith('/balances')) return response([]);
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
  expect(app.root.findAllByType(Field)[0].props.value).toEqual('125.50');
  await act(async () => press('Approve expense'));
  expect(writes).toEqual(['/inbox/alert/approve']);
  await act(async () => app.unmount());
});
