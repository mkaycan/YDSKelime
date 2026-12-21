import React from 'react';
import { Platform, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useAppTheme } from '@/context/ThemeContext';

export const APP_MAX_WIDTH = 600;

interface ResponsiveShellProps {
  children: React.ReactNode;
}

/**
 * Masaüstü tarayıcılarda max-width: 600px ortalanmış mobil konteyner,
 * iOS ve Android cihazlarda tam ekran güvenli alan (SafeAreaView) sağlar.
 */
export function ResponsiveShell({ children }: ResponsiveShellProps) {
  const { palette } = useAppTheme();
  const isWeb = Platform.OS === 'web';

  return (
    <View
      style={[
        styles.outer,
        { backgroundColor: isWeb ? palette.outerBackdrop : palette.background },
      ]}
    >
      <SafeAreaView
        edges={['top', 'bottom']}
        style={[
          styles.inner,
          {
            backgroundColor: palette.background,
            borderColor: isWeb ? palette.border : 'transparent',
          },
          isWeb ? styles.webFrame : undefined,
        ]}
      >
        {children}
      </SafeAreaView>
    </View>
  );
}

const styles = StyleSheet.create({
  outer: {
    flex: 1,
    alignItems: 'center',
    width: '100%',
    ...(Platform.OS === 'web' ? ({ height: '100vh', minHeight: '100vh' } as object) : {}),
  },
  inner: {
    flex: 1,
    width: '100%',
    maxWidth: APP_MAX_WIDTH,
    ...(Platform.OS === 'web' ? ({ height: '100%', overflow: 'hidden' } as object) : {}),
  },
  webFrame: {
    borderLeftWidth: 1,
    borderRightWidth: 1,
    shadowColor: '#000000',
    shadowOpacity: 0.08,
    shadowRadius: 16,
    shadowOffset: { width: 0, height: 2 },
  },
});
