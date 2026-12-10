import { MaterialCommunityIcons } from '@expo/vector-icons';
import { Asset } from 'expo-asset';
import * as ImagePicker from 'expo-image-picker';
import * as Sharing from 'expo-sharing';
import React, { useMemo, useState } from 'react';
import {
  Alert,
  Image,
  Linking,
  Pressable,
  ScrollView,
  Share,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import { SearchInput } from '@/components/common/SearchInput';
import { KeyboardPalette } from '@/constants/keyboardTheme';
import {
  formatNaira,
  formatProductDetails,
  formatProductShare,
  PRODUCT_CATEGORIES,
} from '@/services/catalogueService';
import { Product, ProductCategory } from '@/types/product';

interface CataloguePanelProps {
  palette: KeyboardPalette;
  products: Product[];
  recentProductIds: string[];
  selectedProduct: Product | null;
  onSelectProduct: (product: Product | null) => void;
  onInsertProductText: (productId: string, text: string) => void;
  onAddProduct: (product: Product) => void;
  onBackToKeyboard: () => void;
}

export function CataloguePanel({
  palette,
  products,
  recentProductIds,
  selectedProduct,
  onSelectProduct,
  onInsertProductText,
  onAddProduct,
  onBackToKeyboard,
}: CataloguePanelProps) {
  const [search, setSearch] = useState('');
  const [showSearch, setShowSearch] = useState(false);
  const [category, setCategory] = useState<ProductCategory | 'Recent'>('All');
  const [isAdding, setIsAdding] = useState(false);
  const [newName, setNewName] = useState('');
  const [newPrice, setNewPrice] = useState('');
  const [newCategory, setNewCategory] =
    useState<Exclude<ProductCategory, 'All'>>('Bags');
  const [newDesc, setNewDesc] = useState('');
  const [newImageUri, setNewImageUri] = useState<string | undefined>(undefined);

  const filteredProducts = useMemo(() => {
    const q = search.trim().toLowerCase();
    const base =
      category === 'Recent'
        ? recentProductIds
            .map((id) => products.find((p) => p.id === id))
            .filter((p): p is Product => Boolean(p))
        : products.filter((p) => category === 'All' || p.category === category);

    if (!q) return base;
    return base.filter(
      (p) =>
        p.name.toLowerCase().includes(q) ||
        p.category.toLowerCase().includes(q) ||
        p.description.toLowerCase().includes(q),
    );
  }, [products, recentProductIds, category, search]);

  const handleShareToWhatsApp = async (product: Product) => {
    const message = formatProductShare(product);
    const encoded = encodeURIComponent(message);
    const appUrl = `whatsapp://send?text=${encoded}`;
    const webUrl = `https://wa.me/?text=${encoded}`;

    try {
      const canOpenApp = await Linking.canOpenURL(appUrl);
      if (canOpenApp) {
        await Linking.openURL(appUrl);
        return;
      }
      await Linking.openURL(webUrl);
    } catch {
      Alert.alert(
        'WhatsApp Unavailable',
        'Could not open WhatsApp on this device. Try "Share to Status / Apps" instead.',
      );
    }
  };

  const handlePickProductImage = async () => {
    try {
      const perm = await ImagePicker.requestMediaLibraryPermissionsAsync();
      if (!perm.granted) {
        Alert.alert(
          'Permission Needed',
          'Please allow photo library access to pick a product image.',
        );
        return;
      }
      const res = await ImagePicker.launchImageLibraryAsync({
        mediaTypes: ['images'],
        allowsEditing: true,
        aspect: [1, 1],
        quality: 0.85,
      });
      if (!res.canceled && res.assets[0]?.uri) {
        setNewImageUri(res.assets[0].uri);
      }
    } catch {
      Alert.alert('Error', 'Could not open photo picker.');
    }
  };

  const handleSaveNewProduct = () => {
    const trimmedName = newName.trim();
    const priceNum = parseInt(newPrice.replace(/\D/g, ''), 10);
    if (!trimmedName || Number.isNaN(priceNum) || priceNum <= 0) {
      Alert.alert('Missing Info', 'Enter a product name and price in ₦.');
      return;
    }
    const created: Product = {
      id: `prod-user-${Date.now()}`,
      name: trimmedName,
      priceNaira: priceNum,
      category: newCategory,
      availability: 'In Stock',
      stockCount: 10,
      description:
        newDesc.trim() || `${trimmedName} — available for immediate order.`,
      sku: `USR-${Date.now().toString().slice(-4)}`,
      iconName: 'shopping-outline',
      accentColor: '#25C16F',
      imageUri: newImageUri,
    };
    onAddProduct(created);
    setNewName('');
    setNewPrice('');
    setNewDesc('');
    setNewImageUri(undefined);
    setIsAdding(false);
  };

  const handleShareImage = async (product: Product) => {
    try {
      const available = await Sharing.isAvailableAsync();
      if (!available) {
        await Share.share({
          title: product.name,
          message: formatProductShare(product),
        });
        return;
      }

      let fileUri: string | null = product.imageUri ?? null;
      if (!fileUri && product.image) {
        const asset = Asset.fromModule(product.image as number);
        await asset.downloadAsync();
        fileUri = asset.localUri ?? asset.uri;
      }

      if (!fileUri) {
        await Share.share({
          title: product.name,
          message: formatProductShare(product),
        });
        return;
      }

      const ext = fileUri.toLowerCase().endsWith('.png') ? 'image/png' : 'image/jpeg';
      await Sharing.shareAsync(fileUri, {
        mimeType: ext,
        dialogTitle: `${product.name} — ${formatNaira(product.priceNaira)}`,
      });
    } catch {
      Alert.alert(
        'Share Failed',
        'Could not share the product image on this device.',
      );
    }
  };

  if (isAdding) {
    return (
      <View style={[styles.container, { backgroundColor: palette.screenBg }]}>
        <PanelHeader
          title="Add Product"
          subtitle="Saved locally & synced to keyboard"
          palette={palette}
          onBack={() => setIsAdding(false)}
        />
        <ScrollView
          contentContainerStyle={styles.detailScroll}
          showsVerticalScrollIndicator={false}>
          <Pressable
            onPress={() => void handlePickProductImage()}
            style={[
              styles.addImageBox,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            {newImageUri ? (
              <Image
                source={{ uri: newImageUri }}
                style={styles.detailHeroImage}
                resizeMode="cover"
              />
            ) : (
              <View style={styles.addImagePlaceholder}>
                <MaterialCommunityIcons
                  name="camera-plus-outline"
                  size={30}
                  color={palette.accent}
                />
                <Text style={{ color: palette.accent, fontSize: 12.5, fontWeight: '700' }}>
                  Tap to Upload Product Photo
                </Text>
              </View>
            )}
          </Pressable>

          <TextInput
            value={newName}
            onChangeText={setNewName}
            placeholder="Product Name (e.g. Silk Scarf)"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.addInput,
              {
                backgroundColor: palette.cardBg,
                borderColor: palette.border,
                color: palette.textPrimary,
              },
            ]}
          />

          <TextInput
            value={newPrice}
            onChangeText={setNewPrice}
            keyboardType="numeric"
            placeholder="Price in ₦ (e.g. 8500)"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.addInput,
              {
                backgroundColor: palette.cardBg,
                borderColor: palette.border,
                color: palette.textPrimary,
              },
            ]}
          />

          <ScrollView
            horizontal
            showsHorizontalScrollIndicator={false}
            contentContainerStyle={styles.categoryList}>
            {PRODUCT_CATEGORIES.filter(
              (c): c is Exclude<ProductCategory, 'All'> => c !== 'All',
            ).map((cat) => {
              const active = cat === newCategory;
              return (
                <Pressable
                  key={cat}
                  onPress={() => setNewCategory(cat)}
                  style={[
                    styles.catChip,
                    {
                      backgroundColor: active
                        ? palette.accent
                        : palette.cardBg,
                    },
                  ]}>
                  <Text
                    style={[
                      styles.catChipText,
                      {
                        color: active
                          ? palette.accentText
                          : palette.textPrimary,
                      },
                    ]}>
                    {cat}
                  </Text>
                </Pressable>
              );
            })}
          </ScrollView>

          <TextInput
            value={newDesc}
            onChangeText={setNewDesc}
            placeholder="Short description (optional)"
            placeholderTextColor={palette.textMuted}
            multiline
            style={[
              styles.addInput,
              {
                height: 76,
                textAlignVertical: 'top',
                paddingTop: 10,
                backgroundColor: palette.cardBg,
                borderColor: palette.border,
                color: palette.textPrimary,
              },
            ]}
          />

          <Pressable
            onPress={handleSaveNewProduct}
            style={[
              styles.whatsappAction,
              { backgroundColor: palette.accent },
            ]}>
            <Text style={styles.whatsappActionText}>Save to Catalogue</Text>
          </Pressable>
        </ScrollView>
      </View>
    );
  }

  if (selectedProduct) {
    const statusColor =
      selectedProduct.availability === 'In Stock'
        ? palette.success
        : selectedProduct.availability === 'Low Stock'
          ? palette.warning
          : palette.danger;

    return (
      <View style={[styles.container, { backgroundColor: palette.screenBg }]}>
        <PanelHeader
          title="Product Details"
          subtitle={selectedProduct.sku}
          palette={palette}
          onBack={() => onSelectProduct(null)}
          rightAction={
            <Pressable onPress={onBackToKeyboard} hitSlop={8}>
              <Text style={[styles.doneLink, { color: palette.accent }]}>
                Close
              </Text>
            </Pressable>
          }
        />

        <ScrollView
          contentContainerStyle={styles.detailScroll}
          showsVerticalScrollIndicator={false}>
          <View
            style={[
              styles.detailHero,
              {
                backgroundColor: `${selectedProduct.accentColor}16`,
                borderColor: palette.border,
              },
            ]}>
            {selectedProduct.imageUri || selectedProduct.image ? (
              <Image
                source={
                  selectedProduct.imageUri
                    ? { uri: selectedProduct.imageUri }
                    : selectedProduct.image!
                }
                style={styles.detailHeroImage}
                resizeMode="cover"
              />
            ) : (
              <MaterialCommunityIcons
                name={
                  selectedProduct.iconName as keyof typeof MaterialCommunityIcons.glyphMap
                }
                size={46}
                color={selectedProduct.accentColor}
              />
            )}
            <View
              style={[
                styles.heroBadge,
                { backgroundColor: `${statusColor}1E` },
              ]}>
              <View style={[styles.dot, { backgroundColor: statusColor }]} />
              <Text style={[styles.heroBadgeText, { color: statusColor }]}>
                {selectedProduct.availability} • {selectedProduct.stockCount} left
              </Text>
            </View>
          </View>

          <View
            style={[
              styles.detailCard,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            <Text style={[styles.detailPrice, { color: palette.accent }]}>
              {formatNaira(selectedProduct.priceNaira)}
            </Text>
            <Text style={[styles.detailName, { color: palette.textPrimary }]}>
              {selectedProduct.name}
            </Text>
            <Text style={[styles.catLabel, { color: palette.textMuted }]}>
              Category: {selectedProduct.category}
            </Text>

            <Text style={[styles.detailDesc, { color: palette.textSecondary }]}>
              {selectedProduct.description}
            </Text>

            {selectedProduct.variants && selectedProduct.variants.length > 0 ? (
              <View style={styles.variantRow}>
                {selectedProduct.variants.map((v) => (
                  <View
                    key={v}
                    style={[
                      styles.variantChip,
                      {
                        backgroundColor: palette.inputBg,
                        borderColor: palette.border,
                      },
                    ]}>
                    <Text
                      style={[
                        styles.variantChipText,
                        { color: palette.textSecondary },
                      ]}>
                      {v}
                    </Text>
                  </View>
                ))}
              </View>
            ) : null}
          </View>

          <View style={styles.actionGrid}>
            <Pressable
              onPress={() =>
                onInsertProductText(
                  selectedProduct.id,
                  formatProductDetails(selectedProduct),
                )
              }
              style={({ pressed }) => [
                styles.primaryAction,
                {
                  backgroundColor: pressed
                    ? palette.accentPressed
                    : palette.accent,
                },
              ]}>
              <MaterialCommunityIcons
                name="text-box-plus-outline"
                size={17}
                color={palette.accentText}
              />
              <Text
                style={[styles.primaryActionText, { color: palette.accentText }]}>
                Insert Details
              </Text>
            </Pressable>

            <Pressable
              onPress={() =>
                onInsertProductText(
                  selectedProduct.id,
                  formatProductShare(selectedProduct),
                )
              }
              style={({ pressed }) => [
                styles.secondaryAction,
                {
                  backgroundColor: pressed
                    ? palette.keyPressedBg
                    : palette.accentSoft,
                  borderColor: palette.accent,
                },
              ]}>
              <MaterialCommunityIcons
                name="share-variant-outline"
                size={17}
                color={palette.accent}
              />
              <Text
                style={[styles.secondaryActionText, { color: palette.accent }]}>
                Share Product
              </Text>
            </Pressable>

            <Pressable
              onPress={() =>
                onInsertProductText(
                  selectedProduct.id,
                  formatNaira(selectedProduct.priceNaira),
                )
              }
              style={({ pressed }) => [
                styles.secondaryAction,
                {
                  backgroundColor: pressed
                    ? palette.keyPressedBg
                    : palette.cardBg,
                  borderColor: palette.border,
                },
              ]}>
              <Text
                style={[
                  styles.secondaryActionText,
                  { color: palette.textPrimary },
                ]}>
                Insert Price
              </Text>
            </Pressable>

            <Pressable
              onPress={() =>
                onInsertProductText(selectedProduct.id, selectedProduct.name)
              }
              style={({ pressed }) => [
                styles.secondaryAction,
                {
                  backgroundColor: pressed
                    ? palette.keyPressedBg
                    : palette.cardBg,
                  borderColor: palette.border,
                },
              ]}>
              <Text
                style={[
                  styles.secondaryActionText,
                  { color: palette.textPrimary },
                ]}>
                Insert Name
              </Text>
            </Pressable>

            <Pressable
              onPress={() => void handleShareToWhatsApp(selectedProduct)}
              style={({ pressed }) => [
                styles.whatsappAction,
                {
                  backgroundColor: pressed ? '#1BA45D' : '#25D366',
                },
              ]}>
              <MaterialCommunityIcons
                name="whatsapp"
                size={18}
                color="#FFFFFF"
              />
              <Text style={styles.whatsappActionText}>
                Share to WhatsApp
              </Text>
            </Pressable>

            <Pressable
              onPress={() => void handleShareImage(selectedProduct)}
              style={({ pressed }) => [
                styles.statusAction,
                {
                  backgroundColor: pressed
                    ? palette.keyPressedBg
                    : palette.cardBg,
                  borderColor: palette.accent,
                },
              ]}>
              <MaterialCommunityIcons
                name="image-move"
                size={18}
                color={palette.accent}
              />
              <Text
                style={[
                  styles.secondaryActionText,
                  { color: palette.accent },
                ]}>
                Share Product Image (Status / Apps)
              </Text>
            </Pressable>
          </View>
        </ScrollView>
      </View>
    );
  }

  return (
    <View style={[styles.container, { backgroundColor: palette.screenBg }]}>
      {/* Marketplace Top Header (Image 2 inspired) */}
      <View
        style={[
          styles.marketHeader,
          {
            backgroundColor: palette.headerBg,
            borderBottomColor: palette.border,
          },
        ]}>
        <Pressable
          onPress={onBackToKeyboard}
          hitSlop={8}
          accessibilityLabel="Back to keyboard"
          style={styles.marketBackBtn}>
          <MaterialCommunityIcons
            name="chevron-left"
            size={26}
            color={palette.textPrimary}
          />
        </Pressable>

        <Text style={[styles.marketTitle, { color: palette.textPrimary }]}>
          Marketplace
        </Text>

        <Pressable
          onPress={() => setIsAdding(true)}
          style={[styles.addProdBtn, { backgroundColor: palette.accentSoft }]}>
          <Text style={[styles.addProdBtnText, { color: palette.accent }]}>
            + Add
          </Text>
        </Pressable>

        <Pressable
          onPress={() => setShowSearch((prev) => !prev)}
          hitSlop={8}
          accessibilityLabel="Search products"
          style={[
            styles.marketSearchIconBtn,
            { backgroundColor: showSearch ? palette.accentSoft : 'transparent' },
          ]}>
          <MaterialCommunityIcons
            name="magnify"
            size={22}
            color={showSearch ? palette.accent : palette.textPrimary}
          />
        </Pressable>
      </View>

      {showSearch ? (
        <View style={[styles.searchRow, { backgroundColor: palette.headerBg }]}>
          <SearchInput
            value={search}
            onChangeText={setSearch}
            placeholder="Search products, e.g. Handbag, Ankara..."
            palette={palette}
          />
        </View>
      ) : null}

      {/* Horizontal Pill Row */}
      <View style={[styles.pillsWrapper, { backgroundColor: palette.headerBg }]}>
        <ScrollView
          horizontal
          showsHorizontalScrollIndicator={false}
          contentContainerStyle={styles.categoryList}>
          {(['All', 'Recent', ...PRODUCT_CATEGORIES.filter((c) => c !== 'All')] as const).map(
            (cat) => {
              const active = cat === category;
              return (
                <Pressable
                  key={cat}
                  onPress={() => setCategory(cat)}
                  style={[
                    styles.catChip,
                    {
                      backgroundColor: active
                        ? palette.accent
                        : palette.keyModifierBg,
                    },
                  ]}>
                  <Text
                    style={[
                      styles.catChipText,
                      {
                        color: active
                          ? palette.accentText
                          : palette.textPrimary,
                      },
                    ]}>
                    {cat}
                  </Text>
                </Pressable>
              );
            },
          )}
        </ScrollView>
      </View>

      <ScrollView
        contentContainerStyle={styles.gridScroll}
        showsVerticalScrollIndicator={false}>
        {/* Section Header: Today's picks | Lagos • X items */}
        <View style={styles.sectionHeader}>
          <Text style={[styles.sectionTitle, { color: palette.textPrimary }]}>
            Today&apos;s picks
          </Text>
          <View style={styles.locationRow}>
            <MaterialCommunityIcons
              name="map-marker-outline"
              size={15}
              color={palette.accent}
            />
            <Text style={[styles.locationText, { color: palette.accent }]}>
              Lagos • {filteredProducts.length} items
            </Text>
          </View>
        </View>

        {/* 3-Column Product Grid */}
        {filteredProducts.length === 0 ? (
          <Text style={[styles.emptyText, { color: palette.textMuted }]}>
            No matching products found.
          </Text>
        ) : (
          <View style={styles.grid3Col}>
            {filteredProducts.map((product) => {
              const statusColor =
                product.availability === 'In Stock'
                  ? palette.success
                  : product.availability === 'Low Stock'
                    ? palette.warning
                    : palette.danger;

              return (
                <Pressable
                  key={product.id}
                  onPress={() => onSelectProduct(product)}
                  style={({ pressed }) => [
                    styles.gridTile,
                    {
                      backgroundColor: pressed
                        ? palette.keyPressedBg
                        : palette.cardBg,
                      borderColor: palette.border,
                    },
                  ]}>
                  <View
                    style={[
                      styles.tileImageBox,
                      { backgroundColor: `${product.accentColor}1C` },
                    ]}>
                    {product.imageUri || product.image ? (
                      <Image
                        source={
                          product.imageUri
                            ? { uri: product.imageUri }
                            : product.image!
                        }
                        style={styles.tileImage}
                        resizeMode="cover"
                      />
                    ) : (
                      <MaterialCommunityIcons
                        name={
                          product.iconName as keyof typeof MaterialCommunityIcons.glyphMap
                        }
                        size={32}
                        color={product.accentColor}
                      />
                    )}
                    <View
                      style={[
                        styles.tileStockDot,
                        { backgroundColor: statusColor },
                      ]}
                    />
                  </View>

                  <View style={styles.tileInfo}>
                    <Text
                      numberOfLines={1}
                      style={[styles.tilePrice, { color: palette.accent }]}>
                      {formatNaira(product.priceNaira)}
                    </Text>
                    <Text
                      numberOfLines={2}
                      style={[styles.tileName, { color: palette.textPrimary }]}>
                      {product.name}
                    </Text>
                  </View>
                </Pressable>
              );
            })}
          </View>
        )}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    width: '100%',
  },
  doneLink: {
    fontSize: 13,
    fontWeight: '700',
  },
  marketHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 10,
    paddingVertical: 10,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  marketBackBtn: {
    padding: 4,
    marginRight: 4,
  },
  marketTitle: {
    flex: 1,
    fontSize: 20,
    fontWeight: '800',
    letterSpacing: -0.2,
  },
  marketSearchIconBtn: {
    width: 36,
    height: 36,
    borderRadius: 18,
    alignItems: 'center',
    justifyContent: 'center',
  },
  searchRow: {
    paddingHorizontal: 12,
    paddingBottom: 8,
  },
  pillsWrapper: {
    paddingVertical: 8,
  },
  categoryList: {
    paddingHorizontal: 12,
    gap: 8,
  },
  catChip: {
    paddingHorizontal: 14,
    paddingVertical: 7,
    borderRadius: 18,
  },
  catChipText: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  gridScroll: {
    padding: 10,
    paddingBottom: 28,
    gap: 10,
  },
  sectionHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 2,
  },
  sectionTitle: {
    fontSize: 16,
    fontWeight: '800',
  },
  locationRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 3,
  },
  locationText: {
    fontSize: 12.5,
    fontWeight: '600',
  },
  grid3Col: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 7,
  },
  gridTile: {
    width: '31.8%',
    borderRadius: 10,
    borderWidth: 1,
    overflow: 'hidden',
  },
  tileImageBox: {
    width: '100%',
    aspectRatio: 1.0,
    alignItems: 'center',
    justifyContent: 'center',
    overflow: 'hidden',
  },
  tileImage: {
    width: '100%',
    height: '100%',
  },
  tileStockDot: {
    position: 'absolute',
    top: 7,
    right: 7,
    width: 8,
    height: 8,
    borderRadius: 4,
  },
  tileInfo: {
    padding: 7,
    gap: 2,
  },
  tilePrice: {
    fontSize: 12.5,
    fontWeight: '800',
  },
  tileName: {
    fontSize: 11.5,
    fontWeight: '600',
    lineHeight: 15,
  },
  emptyText: {
    textAlign: 'center',
    paddingVertical: 32,
    fontSize: 13.5,
  },
  detailScroll: {
    padding: 14,
    gap: 12,
  },
  detailHero: {
    borderRadius: 14,
    borderWidth: 1,
    padding: 14,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 12,
  },
  detailHeroImage: {
    width: 160,
    height: 160,
    borderRadius: 14,
  },
  heroBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 12,
  },
  dot: {
    width: 6,
    height: 6,
    borderRadius: 3,
  },
  heroBadgeText: {
    fontSize: 11.5,
    fontWeight: '700',
  },
  detailCard: {
    borderRadius: 12,
    borderWidth: 1,
    padding: 14,
    gap: 6,
  },
  detailPrice: {
    fontSize: 19,
    fontWeight: '800',
  },
  detailName: {
    fontSize: 17,
    fontWeight: '700',
  },
  catLabel: {
    fontSize: 12,
    fontWeight: '500',
  },
  detailDesc: {
    fontSize: 13.5,
    lineHeight: 19,
    marginTop: 4,
  },
  variantRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
    marginTop: 6,
  },
  variantChip: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 8,
    borderWidth: 1,
  },
  variantChipText: {
    fontSize: 11.5,
    fontWeight: '600',
  },
  actionGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 9,
  },
  primaryAction: {
    width: '48.6%',
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 12,
    borderRadius: 10,
  },
  primaryActionText: {
    fontSize: 13,
    fontWeight: '700',
  },
  secondaryAction: {
    width: '48.6%',
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 12,
    borderRadius: 10,
    borderWidth: 1,
  },
  secondaryActionText: {
    fontSize: 13,
    fontWeight: '600',
  },
  whatsappAction: {
    width: '100%',
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    paddingVertical: 12,
    borderRadius: 10,
  },
  whatsappActionText: {
    color: '#FFFFFF',
    fontSize: 13.5,
    fontWeight: '800',
  },
  statusAction: {
    width: '100%',
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    paddingVertical: 11,
    borderRadius: 10,
    borderWidth: 1.5,
  },
  addProdBtn: {
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 14,
    marginRight: 6,
  },
  addProdBtnText: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  addImageBox: {
    borderRadius: 12,
    borderWidth: 1,
    padding: 16,
    alignItems: 'center',
    justifyContent: 'center',
  },
  addImagePlaceholder: {
    alignItems: 'center',
    gap: 6,
    paddingVertical: 14,
  },
  addInput: {
    height: 44,
    borderRadius: 10,
    borderWidth: 1,
    paddingHorizontal: 12,
    fontSize: 13.5,
  },
});
