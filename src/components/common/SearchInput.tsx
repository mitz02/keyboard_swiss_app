import { MaterialCommunityIcons } from '@expo/vector-icons';
import React from 'react';
import { Pressable, StyleSheet, TextInput, View } from 'react-native';

import { KeyboardPalette } from '@/constants/keyboardTheme';

interface SearchInputProps {
  value: string;
  onChangeText: (text: string) => void;
  placeholder: string;
  palette: KeyboardPalette;
}

export function SearchInput({
  value,
  onChangeText,
  placeholder,
  palette,
}: SearchInputProps) {
  return (
    <View
      style={[
        styles.wrapper,
        {
          backgroundColor: palette.inputBg,
          borderColor: palette.border,
        },
      ]}>
      <MaterialCommunityIcons name="magnify" size={16} color={palette.textMuted} />
      <TextInput
        value={value}
        onChangeText={onChangeText}
        placeholder={placeholder}
        placeholderTextColor={palette.textMuted}
        style={[styles.input, { color: palette.textPrimary }]}
        autoCorrect={false}
        autoCapitalize="none"
        returnKeyType="search"
      />
      {value.length > 0 ? (
        <Pressable
          onPress={() => onChangeText('')}
          hitSlop={8}
          accessibilityLabel="Clear search">
          <MaterialCommunityIcons
            name="close-circle"
            size={15}
            color={palette.textMuted}
          />
        </Pressable>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrapper: {
    flexDirection: 'row',
    alignItems: 'center',
    borderRadius: 10,
    borderWidth: 1,
    paddingHorizontal: 10,
    height: 36,
    gap: 8,
  },
  input: {
    flex: 1,
    fontSize: 13,
    paddingVertical: 0,
  },
});
