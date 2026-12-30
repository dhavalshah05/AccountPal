import React, { createContext, useContext, useState } from 'react';
import { useColorScheme } from 'react-native';
import NativeLedger from '../specs/NativeLedger';

export const themeOptions = ['System', 'Light', 'Dark'] as const;
type Preference = (typeof themeOptions)[number];

export const brand = {
  navy: '#202C47',
  green: '#C4EEA0',
  onGreen: '#19233D',
  onNavy: '#FFFFFF',
};

const light = {
  paper: '#F8F8F2',
  surface: '#FFFFFF',
  ink: '#19233D',
  muted: '#536271',
  line: '#DDE1DB',
  primary: brand.navy,
  onAccent: '#FFFFFF',
  teal: '#246850',
  pale: '#E5F0E5',
  amber: '#86501F',
  peach: '#F8EAD9',
  red: '#9F3035',
  errorSurface: '#FAE9E7',
  lavender: '#E6E9F6',
  aqua: '#DFEDEF',
};

const dark: typeof light = {
  paper: '#10151D',
  surface: '#1B2330',
  ink: '#F2F5F9',
  muted: '#B0BDCB',
  line: '#384555',
  primary: brand.green,
  onAccent: '#10151D',
  teal: '#90DFBA',
  pale: '#1D3A34',
  amber: '#FFC48B',
  peach: '#432F23',
  red: '#FFABAB',
  errorSurface: '#43272F',
  lavender: '#303552',
  aqua: '#203D48',
};

function makeTheme(colors: typeof light) {
  return {
    colors,
    card: {
      backgroundColor: colors.surface,
      borderWidth: 1,
      borderColor: colors.line,
      borderRadius: 20,
      padding: 16,
    },
    fieldColors: {
      backgroundColor: colors.surface,
      borderColor: colors.line,
      color: colors.ink,
    },
  };
}

const lightTheme = makeTheme(light);
const darkTheme = makeTheme(dark);
type Theme = typeof lightTheme & {
  preference: Preference;
  selectTheme: (value: Preference) => void;
  isDark: boolean;
};
const ThemeContext = createContext<Theme | null>(null);

function savedPreference(): Preference {
  const saved = NativeLedger.getThemePreference();
  return saved === 'Light' || saved === 'Dark' ? saved : 'System';
}

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  const [preference, setPreference] = useState(savedPreference);
  const scheme = useColorScheme();
  const isDark =
    preference === 'System' ? scheme === 'dark' : preference === 'Dark';
  function selectTheme(value: Preference) {
    setPreference(value);
    NativeLedger.setThemePreference(value);
  }
  return (
    <ThemeContext.Provider
      value={{
        ...(isDark ? darkTheme : lightTheme),
        isDark,
        preference,
        selectTheme,
      }}
    >
      {children}
    </ThemeContext.Provider>
  );
}

export function useTheme() {
  const theme = useContext(ThemeContext);
  if (!theme) throw Error('Missing theme provider');
  return theme;
}
