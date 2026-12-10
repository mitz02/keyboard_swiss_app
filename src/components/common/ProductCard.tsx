import { MaterialCommunityIcons } from '@expo/vector-icons';
import React from 'react';
import { Image, Pressable, StyleSheet, Text, View } from 'react-native';

import { KeyboardPalette } from '@/constants/keyboardTheme';
import { formatNaira } from '@/services/catalogueService';
import { Product } from '@/types/product';

interface ProductCardProps {
  product: Product;
  palette: KeyboardPalette;
  onPress: (product: Product) => void;
  compact?: boolean;
}

export function ProductCard({
  product,
  palette,
  onPress,
  compact = false,
}: ProductCardProps) {
  const statusColor =
    product.availability === 'In Stock'
      ? palette.success
      : product.availability === 'Low Stock'
        ? palette.warning
        : palette.danger;

  return (
    <Pressable
      onPress={() => onPress(product)}
      style={({ pressed }) => [
        styles.card,
        compact && styles.cardCompact,
        {
          backgroundColor: pressed ? palette.keyPressedBg : palette.cardBg,
          borderColor: palette.border,
        },
      ]}>
      {product.imageUri || product.image ? (
        <Image
          source={product.imageUri ? { uri: product.imageUri } : product.image!}
          style={[styles.thumbnail, compact && styles.thumbnailCompact]}
          resizeMode="cover"
        />
      ) : (
        <View
          style={[
            styles.thumbnail,
            compact && styles.thumbnailCompact,
            { backgroundColor: `${product.accentColor}20` },
          ]}>
          <MaterialCommunityIcons
            name={
              product.iconName as keyof typeof MaterialCommunityIcons.glyphMap
            }
            size={compact ? 20 : 22}
            color={product.accentColor}
          />
        </View>
      )}

      <View style={styles.info}>
        <Text
          numberOfLines={1}
          style={[styles.name, { color: palette.textPrimary }]}>
          {product.name}
        </Text>
        <View style={styles.metaRow}>
          <Text style={[styles.price, { color: palette.accent }]}>
            {formatNaira(product.priceNaira)}
          </Text>
          <View style={[styles.badge, { backgroundColor: `${statusColor}1A` }]}>
            <View style={[styles.dot, { backgroundColor: statusColor }]} />
            <Text style={[styles.badgeText, { color: statusColor }]}>
              {product.availability}
            </Text>
          </View>
        </View>
      </View>

      <MaterialCommunityIcons
        name="chevron-right"
        size={18}
        color={palette.textMuted}
      />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  card: {
    flexDirection: 'row',
    alignItems: 'center',
    padding: 10,
    borderRadius: 10,
    borderWidth: 1,
    gap: 10,
  },
  cardCompact: {
    padding: 8,
  },
  thumbnail: {
    width: 42,
    height: 42,
    borderRadius: 9,
    alignItems: 'center',
    justifyContent: 'center',
  },
  thumbnailCompact: {
    width: 36,
    height: 36,
  },
  info: {
    flex: 1,
    gap: 3,
  },
  name: {
    fontSize: 13,
    fontWeight: '600',
  },
  metaRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  price: {
    fontSize: 13,
    fontWeight: '700',
  },
  badge: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 6,
    paddingVertical: 2,
    borderRadius: 6,
    gap: 4,
  },
  dot: {
    width: 5,
    height: 5,
    borderRadius: 3,
  },
  badgeText: {
    fontSize: 10,
    fontWeight: '600',
  },
});
