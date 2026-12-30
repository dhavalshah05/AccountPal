import { GestureHandlerRootView } from 'react-native-gesture-handler';
import { brand, ThemeProvider, themeOptions, useTheme } from './src/theme';
import { PickerProvider } from './src/pickers';
import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Alert,
  BackHandler,
  DeviceEventEmitter,
  Pressable,
  ScrollView,
  StatusBar,
  StyleSheet,
  View,
} from 'react-native';
import { SafeAreaProvider, SafeAreaView } from 'react-native-safe-area-context';
import Svg, { Circle, G, Path, Rect } from 'react-native-svg';
import {
  ArrowLeftRight,
  ArrowRight,
  Check,
  LayoutGrid,
  Scale,
  Inbox as InboxIcon,
  LogOut,
  UserRound,
  Wallet,
  X,
} from 'lucide-react-native';
import { AccountSetup } from './src/setup';
import {
  get,
  login,
  onSessionExpired,
  onSetupRequired,
  save,
  SignedOut,
} from './src/api';
import { Accounts } from './src/accounts';
import NativeLedger from './specs/NativeLedger';
import { Inbox } from './src/inbox';
import { LearningScreen } from './src/learning';
import { Entries } from './src/entries';
import { AccountForm, EntryForm } from './src/forms';
import { WorkspaceContext } from './src/navigation';
import { BreakdownScreen } from './src/breakdown';
import {
  Balances,
  LedgerScreen,
  Overview,
  useReportPeriod,
} from './src/overview';
import {
  Brand,
  Button,
  Chip,
  content,
  ErrorBox,
  errorMessage,
  BackTitle,
  Loading,
  row,
  T,
} from './src/ui';
import type { Page, Profile, Range, Tab } from './src/model';

function LedgerArt() {
  return (
    <View
      accessible={false}
      style={{
        borderRadius: 24,
        overflow: 'hidden',
        backgroundColor: brand.navy,
        aspectRatio: 1.65,
        maxHeight: 242,
      }}
    >
      <Svg width="100%" height="100%" viewBox="0 0 340 206">
        <G fill="none" stroke="#3D4A61" strokeWidth="1">
          <Circle cx="285" cy="10" r="98" />
          <Circle cx="285" cy="10" r="117" />
          <Circle cx="285" cy="10" r="137" />
          <Path d="M0 145h340M0 169h340M0 194h340" />
        </G>
        <G transform="translate(63 36) rotate(-9 103 65)">
          <Rect x="4" y="13" width="210" height="123" rx="12" fill="#759BB0" />
          <Rect x="1" y="6" width="210" height="124" rx="12" fill="#C6D3D5" />
          <Rect width="210" height="124" rx="12" fill="#FBF8E8" />
          <Path d="M102 3v118" stroke="#B7C6B6" strokeWidth="2" />
          <Path
            d="M24 30h49M24 47h58M24 62h58M24 77h58M24 92h36M120 47h63M120 62h63M120 77h63M120 92h44"
            fill="none"
            stroke="#ABB9AD"
            strokeWidth="3"
          />
          <Path d="M153 0h23v37l-12-7-11 7z" fill="#588D6A" />
        </G>
        <Circle cx="259" cy="151" r="23" fill={brand.green} />
        <Path
          d="m249 151 7 7 14-16"
          fill="none"
          stroke={brand.onGreen}
          strokeWidth="4"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </Svg>
    </View>
  );
}
function Welcome({
  busy,
  error,
  signIn,
}: {
  busy: boolean;
  error: string;
  signIn: () => void;
}) {
  const { colors } = useTheme();
  return (
    <ScrollView
      contentContainerStyle={{
        flexGrow: 1,
        padding: 24,
        gap: 20,
        justifyContent: 'space-between',
      }}
    >
      <Brand />
      <View style={{ gap: 22, paddingVertical: 10 }}>
        <LedgerArt />
        <View style={{ gap: 8 }}>
          <T bold size={37} style={{ letterSpacing: -1.6 }}>
            Sign in to your ledger
          </T>
          <T size={16} color={colors.muted}>
            Use the Google account you use for AccountPal.
          </T>
        </View>
        {!!error && <ErrorBox text={error} />}
      </View>
      <Button
        label="Continue with Google"
        icon={ArrowRight}
        onPress={signIn}
        busy={busy}
      />
    </ScrollView>
  );
}

const destinations = [
  { name: 'Entries', icon: ArrowLeftRight },
  { name: 'Overview', icon: LayoutGrid },
  { name: 'Balances', icon: Scale },
  { name: 'Accounts', icon: Wallet },
  { name: 'Inbox', icon: InboxIcon },
] as const;
function Workspace({
  profile,
  logout,
}: {
  profile: Profile;
  logout: () => Promise<void>;
}) {
  const { colors, card, preference, selectTheme } = useTheme();
  const reportPeriod = useReportPeriod();
  const [tab, setTab] = useState<Tab>('Entries'),
    [visited, setVisited] = useState<Tab[]>(['Entries']),
    [pages, setPages] = useState<Page[]>([]);
  const [revision, setRevision] = useState(0),
    [totalsRange, setTotalsRange] = useState<Range>({}),
    [notice, setNotice] = useState(''),
    [busy, setBusy] = useState(false),
    [logoutError, setLogoutError] = useState('');
  const beforeBack = useRef<(() => boolean) | null>(null);
  const page = pages[pages.length - 1];
  const back = useCallback(() => setPages(v => v.slice(0, -1)), []);
  const refresh = useCallback(() => setRevision(v => v + 1), []);
  function goto(next: Tab) {
    setTab(next);
    setVisited(v => (v.includes(next) ? v : [...v, next]));
    setPages([]);
  }
  useEffect(() => {
    async function received() {
      const state = await NativeLedger.inboxState();
      if (state.notice) {
        setNotice(state.notice);
        if (!beforeBack.current) goto('Inbox');
        refresh();
      }
    }
    const events = DeviceEventEmitter.addListener('SmsShared', received);
    received();
    return () => events.remove();
  }, [refresh]);
  useEffect(() => {
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      if (beforeBack.current) return beforeBack.current();
      if (page) {
        back();
        return true;
      }
      if (tab !== 'Entries') {
        goto('Entries');
        return true;
      }
      return false;
    });
    return () => sub.remove();
  }, [page, tab, back]);
  useEffect(() => {
    if (!notice) return;
    const timer = setTimeout(() => setNotice(''), 3300);
    return () => clearTimeout(timer);
  }, [notice]);
  async function leave() {
    setBusy(true);
    setLogoutError('');
    try {
      await logout();
    } catch (e) {
      setLogoutError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  const person = (
    <ScrollView contentContainerStyle={content}>
      <BackTitle title="Profile" back={back} />
      <View style={[card, { padding: 22, gap: 16 }]}>
        <View
          style={{
            width: 58,
            height: 58,
            borderRadius: 19,
            backgroundColor: colors.pale,
            alignItems: 'center',
            justifyContent: 'center',
          }}
        >
          <UserRound color={colors.teal} size={28} />
        </View>
        <View>
          <T size={13} color={colors.muted}>
            Google account
          </T>
          <T selectable bold size={19}>
            {profile.email}
          </T>
        </View>
        <View style={{ height: 1, backgroundColor: colors.line }} />
        <View>
          <T color={colors.muted} size={13}>
            Google user ID
          </T>
          <T selectable>{profile.googleId}</T>
        </View>
      </View>
      <View style={[card, styles.appearance]}>
        <T bold size={18}>
          Appearance
        </T>
        <View style={styles.themeChoices}>
          {themeOptions.map(option => (
            <Chip
              key={option}
              text={option}
              active={preference === option}
              onPress={() => selectTheme(option)}
            />
          ))}
        </View>
      </View>
      {!!logoutError && <ErrorBox text={logoutError} />}
      <Button
        label="Sign out"
        icon={LogOut}
        tone="light"
        busy={busy}
        onPress={() =>
          Alert.alert(
            'Sign out of AccountPal?',
            'Your ledger will be here when you return.',
            [
              { text: 'Cancel', style: 'cancel' },
              { text: 'Sign out', onPress: leave },
            ],
          )
        }
      />
    </ScrollView>
  );
  const tabs = {
    Entries: <Entries />,
    Overview: <Overview period={reportPeriod} />,
    Balances: <Balances period={reportPeriod} />,
    Accounts: <Accounts />,
    Inbox: tab === 'Inbox' && !page ? <Inbox /> : null,
  };
  return (
    <WorkspaceContext.Provider
      value={{
        profile,
        revision,
        open: p => setPages(v => [...v, p]),
        back,
        tab: goto,
        refresh,
        notice: setNotice,
        done: m => {
          back();
          refresh();
          setNotice(m);
        },
        totalsRange,
        setTotalsRange,
        beforeBack,
      }}
    >
      <View style={{ flex: 1 }}>
        {!page && (
          <View
            style={[
              row,
              {
                marginHorizontal: 20,
                paddingTop: 6,
                paddingBottom: 20,
                justifyContent: 'space-between',
              },
            ]}
          >
            <Brand />
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Open profile"
              onPress={() => setPages([{ kind: 'profile' }])}
              style={{
                width: 44,
                height: 44,
                alignItems: 'center',
                justifyContent: 'center',
                backgroundColor: colors.pale,
                borderRadius: 22,
              }}
            >
              <T color={colors.teal} bold>
                {profile.email?.slice(0, 1).toUpperCase() || 'P'}
              </T>
            </Pressable>
          </View>
        )}
        {visited.map(v => (
          <View
            key={v}
            style={{ flex: 1, display: !page && v === tab ? 'flex' : 'none' }}
          >
            {tabs[v]}
          </View>
        ))}
        {page?.kind === 'profile' && person}
        {page?.kind === 'learning' && <LearningScreen />}
        {page?.kind === 'breakdown' && <BreakdownScreen page={page} />}
        {page?.kind === 'ledger' && <LedgerScreen page={page} />}
        {page?.kind === 'account' && <AccountForm account={page.account} />}
        {page?.kind === 'entry' && (
          <EntryForm entry={page.entry} draft={page.draft} />
        )}
        {!!notice && (
          <View
            accessibilityLiveRegion="polite"
            style={[
              row,
              {
                marginHorizontal: 18,
                marginBottom: 6,
                padding: 12,
                borderRadius: 14,
                backgroundColor: colors.pale,
              },
            ]}
          >
            <Check color={colors.teal} size={17} />
            <T style={{ flex: 1 }}>{notice}</T>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Dismiss message"
              hitSlop={8}
              onPress={() => setNotice('')}
            >
              <X size={17} color={colors.muted} />
            </Pressable>
          </View>
        )}
        {!page && (
          <View
            accessibilityRole="tablist"
            style={{
              flexDirection: 'row',
              backgroundColor: colors.surface,
              borderTopWidth: 1,
              borderColor: colors.line,
              paddingTop: 7,
              paddingBottom: 5,
            }}
          >
            {destinations.map(({ name, icon: Icon }) => (
              <Pressable
                accessibilityRole="tab"
                accessibilityLabel={name}
                accessibilityState={{ selected: name === tab }}
                key={name}
                onPress={() => goto(name)}
                style={{
                  flex: 1,
                  alignItems: 'center',
                  gap: 3,
                  paddingVertical: 2,
                }}
              >
                <View
                  style={{
                    paddingHorizontal: 15,
                    paddingVertical: 4,
                    backgroundColor:
                      name === tab ? brand.green : colors.surface,
                    borderRadius: 12,
                  }}
                >
                  <Icon
                    size={21}
                    color={name === tab ? brand.onGreen : colors.muted}
                  />
                </View>
                <T
                  size={12}
                  bold={name === tab}
                  color={name === tab ? colors.ink : colors.muted}
                >
                  {name}
                </T>
              </Pressable>
            ))}
          </View>
        )}
      </View>
    </WorkspaceContext.Provider>
  );
}

export default function App() {
  return (
    <ThemeProvider>
      <AccountPal />
    </ThemeProvider>
  );
}

function AccountPal() {
  const { colors, isDark } = useTheme();
  const [profile, setProfile] = useState<Profile | null>(null),
    [boot, setBoot] = useState(true),
    [busy, setBusy] = useState(false),
    [error, setError] = useState(''),
    [offline, setOffline] = useState(false);
  async function check() {
    setBoot(true);
    setOffline(false);
    setError('');
    try {
      setProfile(await get<Profile>('/profile'));
    } catch (e) {
      if (!(e instanceof SignedOut)) {
        setOffline(true);
        setError(errorMessage(e));
      }
    } finally {
      setBoot(false);
    }
  }
  useEffect(() => {
    onSessionExpired(() => {
      setProfile(null);
    });
    onSetupRequired(() =>
      setProfile(current => current && { ...current, setupRequired: true }),
    );
    check();
    return () => {
      onSessionExpired();
      onSetupRequired();
    };
  }, []);
  async function signIn() {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      await login();
      setProfile(await get<Profile>('/profile'));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  async function logout() {
    await save('/logout');
    setProfile(null);
    setError('');
  }
  return (
    <GestureHandlerRootView style={{ flex: 1 }}>
      <SafeAreaProvider>
        <PickerProvider key={profile ? 'workspace' : 'welcome'}>
          <StatusBar barStyle={isDark ? 'light-content' : 'dark-content'} />
          <SafeAreaView style={{ flex: 1, backgroundColor: colors.paper }}>
            {boot ? (
              <Loading />
            ) : profile?.setupRequired ? (
              <AccountSetup finished={check} logout={logout} />
            ) : profile ? (
              <Workspace profile={profile} logout={logout} />
            ) : offline ? (
              <View style={{ padding: 22, gap: 20 }}>
                <Brand />
                <ErrorBox text={error} retry={check} />
              </View>
            ) : (
              <Welcome busy={busy} error={error} signIn={signIn} />
            )}
          </SafeAreaView>
        </PickerProvider>
      </SafeAreaProvider>
    </GestureHandlerRootView>
  );
}

const styles = StyleSheet.create({
  appearance: { gap: 12 },
  themeChoices: { ...row, flexWrap: 'wrap' },
});
