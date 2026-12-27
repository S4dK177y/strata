"use client";

import { useCallback, useState, type SetStateAction } from "react";

/**
 * React 19 effect-free state synchronized with a server-provided prop.
 * Whenever `serverValue` reference changes (e.g. after `router.refresh()`),
 * the hook immediately returns the fresh `serverValue` during render with zero
 * cascading `useEffect` re-renders.
 */
export function useSyncedState<T>(
  serverValue: T
): [T, (next: SetStateAction<T>) => void] {
  const [state, setState] = useState<{ base: T; value: T }>({
    base: serverValue,
    value: serverValue,
  });

  const current = Object.is(state.base, serverValue) ? state.value : serverValue;

  const setValue = useCallback(
    (next: SetStateAction<T>) => {
      setState((prev) => {
        const prevCurrent = Object.is(prev.base, serverValue) ? prev.value : serverValue;
        const resolved =
          typeof next === "function"
            ? (next as (prevState: T) => T)(prevCurrent)
            : next;
        return { base: serverValue, value: resolved };
      });
    },
    [serverValue]
  );

  return [current, setValue];
}
