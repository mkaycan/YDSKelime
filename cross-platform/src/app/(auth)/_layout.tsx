import { Stack } from 'expo-router';
import React from 'react';
import { useColorScheme } from 'react-native';
import { getPalette } from '@/theme/colors';

export default function AuthLayout() {
  const palette = getPalette(useColorScheme());

  return (
    <Stack
      screenOptions={{
        headerShown: false,
        contentStyle: { backgroundColor: palette.background },
      }}
    >
      <Stack.Screen name="login" />
      <Stack.Screen name="register" />
    </Stack>
  );
}
