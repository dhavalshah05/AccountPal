import { createContext, useContext, type MutableRefObject } from 'react';
import type { Page, Profile, Range, Tab } from './model';

export type Navigation = {
  profile: Profile;
  revision: number;
  open: (page: Page) => void;
  back: () => void;
  tab: (tab: Tab) => void;
  refresh: () => void;
  done: (message: string) => void;
  notice: (message: string) => void;
  totalsRange: Range;
  setTotalsRange: (range: Range) => void;
  beforeBack: MutableRefObject<(() => boolean) | null>;
};
export const WorkspaceContext = createContext<Navigation | null>(null);
export function useWorkspace() {
  const nav = useContext(WorkspaceContext);
  if (!nav) throw Error('Missing workspace');
  return nav;
}
