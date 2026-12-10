import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useMemo, useState } from 'react';
import {
  Image,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import { SearchInput } from '@/components/common/SearchInput';
import { KeyboardPalette } from '@/constants/keyboardTheme';
import { formatNaira } from '@/services/catalogueService';
import { Product } from '@/types/product';

interface StockManagerPanelProps {
  palette: KeyboardPalette;
  products: Product[];
  onAdjustStock: (productId: string, delta: number) => void;
  onInsertAvailability: (text: string) => void;
  onOpenAddProduct: () => void;
  onBackToKeyboard: () => void;
}

export function StockManagerPanel({
  palette,
  products,
  onAdjustStock,
  onInsertAvailability,
  onOpenAddProduct,
  onBackToKeyboard,
}: StockManagerPanelProps) {
  const [search, setSearch] = useState('');
  const [filter, setFilter] = useState<'all' | 'alerts' | 'in_stock'>('all');

  const lowStockProducts = useMemo(
    () => products.filter((p) => p.stockCount <= 5),
    [products],
  );

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return products.filter((p) => {
      const matchesFilter =
        filter === 'all'
          ? true
          : filter === 'alerts'
            ? p.stockCount <= 5
            : p.stockCount > 5;
      const matchesQuery =
        !q ||
        p.name.toLowerCase().includes(q) ||
        p.category.toLowerCase().includes(q) ||
        p.sku.toLowerCase().includes(q);
      return matchesFilter && matchesQuery;
    });
  }, [products, filter, search]);

  return (
    <View style={[styles.container, { backgroundColor: palette.screenBg }]}>
      <PanelHeader
        title="Stock Manager"
        subtitle={`${products.length} products • ${lowStockProducts.length} alerts`}
        palette={palette}
        onBack={onBackToKeyboard}
        rightAction={
          <Pressable
            onPress={onOpenAddProduct}
            style={[styles.addBtn, { backgroundColor: palette.accentSoft }]}>
            <Text style={[styles.addBtnText, { color: palette.accent }]}>
              + Product
            </Text>
          </Pressable>
        }
      />

      <ScrollView
        contentContainerStyle={styles.scroll}
        showsVerticalScrollIndicator={false}>
        {/* Low-Stock Alert Banner */}
        {lowStockProducts.length > 0 ? (
          <Pressable
            onPress={() => setFilter(filter === 'alerts' ? 'all' : 'alerts')}
            style={[
              styles.alertBanner,
              {
                backgroundColor: 'rgba(245, 158, 11, 0.14)',
                borderColor: palette.warning,
              },
            ]}>
            <MaterialCommunityIcons
              name="alert-outline"
              size={18}
              color={palette.warning}
            />
            <View style={styles.alertTextCol}>
              <Text style={[styles.alertTitle, { color: palette.warning }]}>
                {lowStockProducts.length} Low / Out-of-Stock Alert
                {lowStockProducts.length > 1 ? 's' : ''}
              </Text>
              <Text
                numberOfLines={1}
                style={[styles.alertSub, { color: palette.textSecondary }]}>
                {lowStockProducts.map((p) => `${p.name} (${p.stockCount})`).join(', ')}
              </Text>
            </View>
          </Pressable>
        ) : null}

        <SearchInput
          value={search}
          onChangeText={setSearch}
          placeholder="Check availability or search SKU..."
          palette={palette}
        />

        {/* Filter Chips */}
        <View style={styles.filterRow}>
          {(
            [
              ['all', `All (${products.length})`],
              ['alerts', `Low / Out (${lowStockProducts.length})`],
              ['in_stock', 'Healthy Stock'],
            ] as const
          ).map(([id, label]) => {
            const active = filter === id;
            return (
              <Pressable
                key={id}
                onPress={() => setFilter(id)}
                style={[
                  styles.filterChip,
                  {
                    backgroundColor: active ? palette.accent : palette.cardBg,
                    borderColor: active ? palette.accent : palette.border,
                  },
                ]}>
                <Text
                  style={[
                    styles.filterText,
                    { color: active ? '#FFFFFF' : palette.textPrimary },
                  ]}>
                  {label}
                </Text>
              </Pressable>
            );
          })}
        </View>

        {/* Product Stock Cards */}
        {filtered.map((product) => {
          const statusColor =
            product.stockCount <= 0
              ? palette.danger
              : product.stockCount <= 5
                ? palette.warning
                : palette.success;

          const availabilityReply =
            product.stockCount > 0
              ? `Yes, *${product.name}* is available in stock (${product.stockCount} left) — ${formatNaira(product.priceNaira)}.`
              : `Sorry, *${product.name}* is currently out of stock. Would you like an alternative?`;

          return (
            <View
              key={product.id}
              style={[
                styles.card,
                { backgroundColor: palette.cardBg, borderColor: palette.border },
              ]}>
              <View style={styles.cardTop}>
                {product.imageUri || product.image ? (
                  <Image
                    source={
                      product.imageUri
                        ? { uri: product.imageUri }
                        : product.image!
                    }
                    style={styles.thumb}
                    resizeMode="cover"
                  />
                ) : (
                  <View
                    style={[
                      styles.thumb,
                      {
                        backgroundColor: `${product.accentColor}20`,
                        alignItems: 'center',
                        justifyContent: 'center',
                      },
                    ]}>
                    <MaterialCommunityIcons
                      name={
                        product.iconName as keyof typeof MaterialCommunityIcons.glyphMap
                      }
                      size={22}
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
                  <Text style={[styles.price, { color: palette.accent }]}>
                    {formatNaira(product.priceNaira)} • {product.sku}
                  </Text>
                </View>

                <View
                  style={[
                    styles.qtyBadge,
                    { backgroundColor: `${statusColor}1A` },
                  ]}>
                  <Text style={[styles.qtyBadgeText, { color: statusColor }]}>
                    {product.stockCount} left
                  </Text>
                </View>
              </View>

              <View style={styles.controlsRow}>
                <Pressable
                  onPress={() => onAdjustStock(product.id, -1)}
                  disabled={product.stockCount <= 0}
                  style={[
                    styles.adjBtn,
                    {
                      backgroundColor: palette.inputBg,
                      borderColor: palette.border,
                      opacity: product.stockCount <= 0 ? 0.45 : 1,
                    },
                  ]}>
                  <Text style={[styles.adjText, { color: palette.danger }]}>
                    -1 Sale
                  </Text>
                </Pressable>

                <Pressable
                  onPress={() => onAdjustStock(product.id, 1)}
                  style={[
                    styles.adjBtn,
                    {
                      backgroundColor: palette.inputBg,
                      borderColor: palette.border,
                    },
                  ]}>
                  <Text style={[styles.adjText, { color: palette.accent }]}>
                    +1 Restock
                  </Text>
                </Pressable>

                <Pressable
                  onPress={() => onAdjustStock(product.id, 5)}
                  style={[
                    styles.adjBtn,
                    {
                      backgroundColor: palette.inputBg,
                      borderColor: palette.border,
                    },
                  ]}>
                  <Text style={[styles.adjText, { color: palette.accent }]}>
                    +5
                  </Text>
                </Pressable>

                <Pressable
                  onPress={() => {
                    onInsertAvailability(availabilityReply);
                    onBackToKeyboard();
                  }}
                  style={[
                    styles.replyBtn,
                    { backgroundColor: palette.accent },
                  ]}>
                  <Text style={styles.replyBtnText}>Reply Stock</Text>
                </Pressable>
              </View>
            </View>
          );
        })}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    width: '100%',
  },
  addBtn: {
    paddingHorizontal: 9,
    paddingVertical: 5,
    borderRadius: 8,
  },
  addBtnText: {
    fontSize: 11.5,
    fontWeight: '700',
  },
  scroll: {
    padding: 12,
    gap: 10,
    paddingBottom: 28,
  },
  alertBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    padding: 10,
    borderRadius: 10,
    borderWidth: 1,
    gap: 9,
  },
  alertTextCol: {
    flex: 1,
    gap: 1,
  },
  alertTitle: {
    fontSize: 12.5,
    fontWeight: '800',
  },
  alertSub: {
    fontSize: 11.5,
  },
  filterRow: {
    flexDirection: 'row',
    gap: 7,
  },
  filterChip: {
    paddingHorizontal: 11,
    paddingVertical: 6,
    borderRadius: 14,
    borderWidth: 1,
  },
  filterText: {
    fontSize: 11.5,
    fontWeight: '700',
  },
  card: {
    borderRadius: 12,
    borderWidth: 1,
    padding: 10,
    gap: 9,
  },
  cardTop: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  thumb: {
    width: 42,
    height: 42,
    borderRadius: 9,
  },
  info: {
    flex: 1,
    gap: 2,
  },
  name: {
    fontSize: 13.5,
    fontWeight: '700',
  },
  price: {
    fontSize: 11.5,
    fontWeight: '600',
  },
  qtyBadge: {
    paddingHorizontal: 8,
    paddingVertical: 4,
    borderRadius: 8,
  },
  qtyBadgeText: {
    fontSize: 11.5,
    fontWeight: '800',
  },
  controlsRow: {
    flexDirection: 'row',
    gap: 6,
  },
  adjBtn: {
    paddingHorizontal: 10,
    paddingVertical: 7,
    borderRadius: 8,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  adjText: {
    fontSize: 11.5,
    fontWeight: '700',
  },
  replyBtn: {
    flex: 1,
    paddingVertical: 7,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
  replyBtnText: {
    color: '#FFFFFF',
    fontSize: 12,
    fontWeight: '700',
  },
});
