import { Image, type ImageSource } from 'expo-image';
import { useState } from 'react';
import {
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  type TextInputInstance,
  type TextInputProps,
  View,
} from 'react-native';

import { Brand, FigmaSpace, InterFonts, Radius, Ring, Spacing } from '@/constants/theme';

type FormFieldProps = Omit<TextInputProps, 'style' | 'secureTextEntry'> & {
  label: string;
  icon: ImageSource;
  error?: string;
  /** Hides the text and adds a show/hide eye button. */
  password?: boolean;
  inputRef?: React.Ref<TextInputInstance>;
};

/** Labelled text input with a leading icon, focus/error states and an optional password toggle. */
export function FormField({
  label,
  icon,
  error,
  password = false,
  inputRef,
  onFocus,
  onBlur,
  ...inputProps
}: FormFieldProps) {
  const [focused, setFocused] = useState(false);
  const [revealed, setRevealed] = useState(false);

  return (
    <View style={styles.field}>
      <Text style={styles.label}>{label}</Text>
      <View style={[styles.input, error ? styles.inputError : focused ? styles.inputFocused : null]}>
        <Image source={icon} style={styles.icon} contentFit="contain" />
        <TextInput
          {...inputProps}
          ref={inputRef}
          style={[styles.value, password && styles.valueMuted]}
          secureTextEntry={password && !revealed}
          onFocus={(event) => {
            setFocused(true);
            onFocus?.(event);
          }}
          onBlur={(event) => {
            setFocused(false);
            onBlur?.(event);
          }}
          selectionColor={Brand.bgBrand}
        />
        {password ? (
          <Pressable
            onPress={() => setRevealed((current) => !current)}
            hitSlop={10}
            accessibilityRole="button"
            accessibilityLabel={revealed ? 'Hide password' : 'Show password'}>
            {/* Keyed so expo-image swaps the SVG instead of keeping the previous one. */}
            <Image
              key={revealed ? 'eye-off' : 'eye'}
              source={
                revealed
                  ? require('@/assets/images/login/eye-off.svg')
                  : require('@/assets/images/login/eye.svg')
              }
              style={styles.icon}
              contentFit="contain"
            />
          </Pressable>
        ) : null}
      </View>
      {error ? <Text style={styles.error}>{error}</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  field: {
    alignSelf: 'stretch',
    gap: FigmaSpace.onePointFive,
  },
  label: {
    fontFamily: InterFonts.medium,
    fontSize: 13,
    lineHeight: 18,
    color: Brand.textPrimary,
  },
  input: {
    alignSelf: 'stretch',
    height: 40,
    flexDirection: 'row',
    alignItems: 'center',
    gap: Spacing.two,
    paddingHorizontal: FigmaSpace.three,
    backgroundColor: Brand.bgSurface,
    borderWidth: 1,
    borderColor: Brand.borderDefault,
    borderRadius: Radius.md,
  },
  inputFocused: {
    borderWidth: 1.5,
    borderColor: Brand.borderFocus,
    boxShadow: `0 0 0 3px ${Ring.focus}`,
  },
  inputError: {
    borderWidth: 1.5,
    borderColor: Brand.dangerFg,
    boxShadow: `0 0 0 3px ${Ring.danger}`,
  },
  icon: {
    width: 18,
    height: 18,
  },
  value: {
    flex: 1,
    padding: 0,
    fontFamily: InterFonts.regular,
    fontSize: 14,
    lineHeight: 20,
    color: Brand.textPrimary,
  },
  valueMuted: {
    color: Brand.textTertiary,
  },
  error: {
    fontFamily: InterFonts.regular,
    fontSize: 12,
    lineHeight: 16,
    color: Brand.dangerFg,
  },
});
