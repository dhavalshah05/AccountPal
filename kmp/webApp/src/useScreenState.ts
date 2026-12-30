import { useCallback, useSyncExternalStore } from "react"
import type { ScreenStore } from "./kotlin"

export function useScreenState<Snapshot, Actions>(store: ScreenStore<Snapshot, Actions>) {
  const subscribe = useCallback((notify: () => void) => store.subscribe(notify), [store])
  return useSyncExternalStore(subscribe, () => store.getSnapshot())
}
