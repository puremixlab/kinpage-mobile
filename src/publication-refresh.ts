import { useFocusEffect } from '@react-navigation/native';
import { useCallback, useRef } from 'react';
import { AppState } from 'react-native';
import { MobileError } from './network';

export function usePublicationRefresh(load: (visible: () => boolean) => Promise<boolean>) {
  const request = useRef<() => void>(() => {});
  useFocusEffect(useCallback(() => {
    let focused = true;
    let running = false;
    let requested = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const visible = () => focused && (AppState.currentState == null || AppState.currentState === 'active');

    async function refresh() {
      clearTimeout(timer);
      if (!visible()) return;
      if (running) {
        requested = true;
        return;
      }
      running = true;
      let again = false;
      try {
        again = await load(visible);
      } finally {
        running = false;
        if (visible()) {
          if (requested) {
            requested = false;
            void refresh();
          } else if (again) timer = setTimeout(() => { void refresh(); }, 5_000);
        }
      }
    }
    request.current = () => { void refresh(); };
    const subscription = AppState.addEventListener('change', (state) => {
      if (state === 'active') void refresh();
      else clearTimeout(timer);
    });
    void refresh();
    return () => {
      focused = false;
      clearTimeout(timer);
      subscription.remove();
    };
  }, [load]));
  return useCallback(() => request.current(), []);
}

export function isDesktopOffline(error: unknown) {
  return error instanceof MobileError && (error.code === 'network' || error.code === 'timeout');
}

export function canRetryPublicationRead(error: unknown) {
  return isDesktopOffline(error) || (error instanceof MobileError &&
    (error.code === 'desktop_error' || error.code === 'publish_failed'));
}
