import { MaterialCommunityIcons } from '@expo/vector-icons';
import * as ImagePicker from 'expo-image-picker';
import * as Sharing from 'expo-sharing';
import React, { ComponentRef, useEffect, useMemo, useRef, useState } from 'react';
import {
  ActivityIndicator,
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
import { captureRef } from 'react-native-view-shot';

import { PanelHeader } from '@/components/common/PanelHeader';
import { KeyboardPalette } from '@/constants/keyboardTheme';
import {
  DEFAULT_RECEIPT_BRAND,
  formatReceiptText,
  INITIAL_RECEIPT_ITEMS,
  loadReceiptBrand,
  RECEIPT_ACCENT_COLORS,
  saveReceiptBrand,
} from '@/services/receiptService';
import { ReceiptBrandProfile, ReceiptLineItem } from '@/types/keyboard';
import { Product } from '@/types/product';

interface ReceiptGeneratorPanelProps {
  palette: KeyboardPalette;
  products: Product[];
  onInsertToChat: (text: string) => void;
  onBackToKeyboard: () => void;
}

const PAYMENT_METHODS = ['Bank Transfer', 'KoraPay', 'POS', 'Cash'];

const SPECTRUM_COLORS = [
  '#25C16F', '#10B981', '#059669', '#047857', '#14B8A6', '#06B6D4',
  '#0EA5E9', '#2563EB', '#4F46E5', '#7C3AED', '#8B5CF6', '#A855F7',
  '#D946EF', '#EC4899', '#F43F5E', '#EF4444', '#EA580C', '#F97316',
  '#F59E0B', '#EAB308', '#84CC16', '#374151', '#1E293B', '#111827',
];

export function ReceiptGeneratorPanel({
  palette,
  products,
  onInsertToChat,
  onBackToKeyboard,
}: ReceiptGeneratorPanelProps) {
  const [tab, setTab] = useState<'preview' | 'customize'>('preview');
  const [brand, setBrand] = useState<ReceiptBrandProfile>(DEFAULT_RECEIPT_BRAND);
  const [customerName, setCustomerName] = useState('Amina Bello');
  const [items, setItems] = useState<ReceiptLineItem[]>(INITIAL_RECEIPT_ITEMS);
  const [deliveryFeeText, setDeliveryFeeText] = useState('2500');
  const [discountText, setDiscountText] = useState('0');
  const [paymentMethod, setPaymentMethod] = useState('Bank Transfer');
  const [status, setStatus] = useState<'PAID' | 'PENDING'>('PAID');
  const [customItemName, setCustomItemName] = useState('');
  const [customItemPrice, setCustomItemPrice] = useState('');
  const [isExporting, setIsExporting] = useState(false);
  const [showColorPicker, setShowColorPicker] = useState(false);
  const [hexInput, setHexInput] = useState(DEFAULT_RECEIPT_BRAND.accentColor);

  const [receiptNo] = useState(() => `#KR-${Math.floor(1000 + Math.random() * 9000)}`);
  const [dateLabel] = useState(() => {
    const now = new Date();
    return now.toLocaleDateString('en-NG', {
      day: '2-digit',
      month: 'short',
      year: 'numeric',
    });
  });

  const receiptCardRef = useRef<ComponentRef<typeof View>>(null);

  useEffect(() => {
    let mounted = true;
    void loadReceiptBrand().then((loaded) => {
      if (mounted) setBrand(loaded);
    });
    return () => {
      mounted = false;
    };
  }, []);

  const updateBrand = (patch: Partial<ReceiptBrandProfile>) => {
    setBrand((prev) => {
      const next = { ...prev, ...patch };
      void saveReceiptBrand(next);
      return next;
    });
  };

  const deliveryFeeNaira = useMemo(() => {
    const n = parseInt(deliveryFeeText.replace(/\D/g, ''), 10);
    return Number.isNaN(n) ? 0 : n;
  }, [deliveryFeeText]);

  const discountNaira = useMemo(() => {
    const n = parseInt(discountText.replace(/\D/g, ''), 10);
    return Number.isNaN(n) ? 0 : n;
  }, [discountText]);

  const subtotal = useMemo(
    () => items.reduce((sum, item) => sum + item.qty * item.unitPriceNaira, 0),
    [items],
  );

  const total = Math.max(0, subtotal + deliveryFeeNaira - discountNaira);

  const handlePickLogo = async () => {
    try {
      const perm = await ImagePicker.requestMediaLibraryPermissionsAsync();
      if (!perm.granted) {
        Alert.alert(
          'Permission Needed',
          'Please allow photo library access to upload your business logo.',
        );
        return;
      }
      const res = await ImagePicker.launchImageLibraryAsync({
        mediaTypes: ['images'],
        allowsEditing: true,
        aspect: [1, 1],
        quality: 0.9,
      });
      if (!res.canceled && res.assets[0]?.uri) {
        updateBrand({ logoUri: res.assets[0].uri });
      }
    } catch {
      Alert.alert('Upload Failed', 'Could not open image picker.');
    }
  };

  const handleAddProductItem = (product: Product) => {
    setItems((prev) => {
      const existing = prev.find((i) => i.name === product.name);
      if (existing) {
        return prev.map((i) =>
          i.id === existing.id ? { ...i, qty: i.qty + 1 } : i,
        );
      }
      return [
        ...prev,
        {
          id: `ri-${Date.now()}-${product.id}`,
          name: product.name,
          qty: 1,
          unitPriceNaira: product.priceNaira,
        },
      ];
    });
  };

  const handleAddCustomItem = () => {
    const name = customItemName.trim();
    const price = parseInt(customItemPrice.replace(/\D/g, ''), 10);
    if (!name || Number.isNaN(price) || price <= 0) return;
    setItems((prev) => [
      ...prev,
      {
        id: `ri-${Date.now()}`,
        name,
        qty: 1,
        unitPriceNaira: price,
      },
    ]);
    setCustomItemName('');
    setCustomItemPrice('');
  };

  const updateItemQty = (id: string, delta: number) => {
    setItems((prev) =>
      prev
        .map((item) =>
          item.id === id ? { ...item, qty: item.qty + delta } : item,
        )
        .filter((item) => item.qty > 0),
    );
  };

  const receiptText = useMemo(
    () =>
      formatReceiptText({
        receiptNo,
        dateLabel,
        brand,
        customerName,
        items,
        deliveryFeeNaira,
        discountNaira,
        paymentMethod,
        status,
      }),
    [
      receiptNo,
      dateLabel,
      brand,
      customerName,
      items,
      deliveryFeeNaira,
      discountNaira,
      paymentMethod,
      status,
    ],
  );

  const handleShareImage = async () => {
    if (!receiptCardRef.current) return;
    setIsExporting(true);
    try {
      const uri = await captureRef(receiptCardRef.current, {
        format: 'png',
        quality: 1,
      });
      const canShare = await Sharing.isAvailableAsync();
      if (canShare) {
        await Sharing.shareAsync(uri, {
          mimeType: 'image/png',
          dialogTitle: `Receipt ${receiptNo} — ${brand.businessName}`,
        });
      } else {
        await Share.share({
          title: `Receipt ${receiptNo}`,
          message: receiptText,
        });
      }
    } catch {
      Alert.alert(
        'Share Failed',
        'Could not export the receipt image on this device. Try "Share Text to WhatsApp".',
      );
    } finally {
      setIsExporting(false);
    }
  };

  const handleShareWhatsAppText = async () => {
    const encoded = encodeURIComponent(receiptText);
    const appUrl = `whatsapp://send?text=${encoded}`;
    const webUrl = `https://wa.me/?text=${encoded}`;
    try {
      const canOpen = await Linking.canOpenURL(appUrl);
      await Linking.openURL(canOpen ? appUrl : webUrl);
    } catch {
      Alert.alert(
        'WhatsApp Unavailable',
        'Could not open WhatsApp on this device.',
      );
    }
  };

  return (
    <View style={[styles.container, { backgroundColor: palette.screenBg }]}>
      <PanelHeader
        title="Receipt Generator"
        subtitle={brand.businessName}
        palette={palette}
        onBack={onBackToKeyboard}
      />

      {/* Tab Switcher */}
      <View
        style={[
          styles.tabBar,
          { backgroundColor: palette.headerBg, borderBottomColor: palette.border },
        ]}>
        <Pressable
          onPress={() => setTab('preview')}
          style={[
            styles.tabPill,
            {
              backgroundColor:
                tab === 'preview' ? brand.accentColor : palette.keyModifierBg,
            },
          ]}>
          <MaterialCommunityIcons
            name="receipt-text-outline"
            size={15}
            color={tab === 'preview' ? '#FFFFFF' : palette.textPrimary}
          />
          <Text
            style={[
              styles.tabText,
              { color: tab === 'preview' ? '#FFFFFF' : palette.textPrimary },
            ]}>
            Preview & Share
          </Text>
        </Pressable>

        <Pressable
          onPress={() => setTab('customize')}
          style={[
            styles.tabPill,
            {
              backgroundColor:
                tab === 'customize' ? brand.accentColor : palette.keyModifierBg,
            },
          ]}>
          <MaterialCommunityIcons
            name="palette-outline"
            size={15}
            color={tab === 'customize' ? '#FFFFFF' : palette.textPrimary}
          />
          <Text
            style={[
              styles.tabText,
              { color: tab === 'customize' ? '#FFFFFF' : palette.textPrimary },
            ]}>
            Customize & Logo
          </Text>
        </Pressable>
      </View>

      {tab === 'preview' ? (
        <ScrollView
          contentContainerStyle={styles.scroll}
          showsVerticalScrollIndicator={false}>
          {/* Capturable Visual Receipt Card */}
          <View
            ref={receiptCardRef}
            collapsable={false}
            style={styles.receiptPaper}>
            {/* Top Brand Accent Strip */}
            <View
              style={[styles.topStrip, { backgroundColor: brand.accentColor }]}
            />

            {/* Header: Logo + Business Info */}
            <View style={styles.receiptHeader}>
              {brand.logoUri ? (
                <Image
                  source={{ uri: brand.logoUri }}
                  style={styles.logoImage}
                  resizeMode="cover"
                />
              ) : (
                <View
                  style={[
                    styles.logoFallback,
                    { backgroundColor: `${brand.accentColor}20` },
                  ]}>
                  <Text
                    style={[
                      styles.logoInitials,
                      { color: brand.accentColor },
                    ]}>
                    {brand.businessName
                      .split(/\s+/)
                      .slice(0, 2)
                      .map((w) => w[0]?.toUpperCase() ?? '')
                      .join('') || 'KR'}
                  </Text>
                </View>
              )}

              <Text style={styles.bizName}>{brand.businessName}</Text>
              {brand.tagline ? (
                <Text style={styles.bizTagline}>{brand.tagline}</Text>
              ) : null}
              {brand.phone ? (
                <Text style={styles.bizPhone}>{brand.phone}</Text>
              ) : null}

              <View
                style={[
                  styles.statusBadge,
                  {
                    backgroundColor:
                      status === 'PAID' ? `${brand.accentColor}1E` : '#FEF3C7',
                  },
                ]}>
                <MaterialCommunityIcons
                  name={
                    status === 'PAID' ? 'check-decagram' : 'clock-outline'
                  }
                  size={13}
                  color={status === 'PAID' ? brand.accentColor : '#D97706'}
                />
                <Text
                  style={[
                    styles.statusBadgeText,
                    {
                      color: status === 'PAID' ? brand.accentColor : '#B45309',
                    },
                  ]}>
                  {status === 'PAID' ? 'PAID • VERIFIED' : 'PAYMENT PENDING'}
                </Text>
              </View>
            </View>

            {/* Perforated Ticket Divider */}
            <View style={styles.perforatedRow}>
              <View
                style={[styles.notchLeft, { backgroundColor: palette.screenBg }]}
              />
              <View style={styles.dashedLine} />
              <View
                style={[
                  styles.notchRight,
                  { backgroundColor: palette.screenBg },
                ]}
              />
            </View>

            {/* Meta Info */}
            <View style={styles.metaGrid}>
              <View style={styles.metaRow}>
                <Text style={styles.metaLabel}>Receipt No.</Text>
                <Text style={styles.metaValue}>{receiptNo}</Text>
              </View>
              <View style={styles.metaRow}>
                <Text style={styles.metaLabel}>Date</Text>
                <Text style={styles.metaValue}>{dateLabel}</Text>
              </View>
              <View style={styles.metaRow}>
                <Text style={styles.metaLabel}>Customer</Text>
                <Text style={styles.metaValue}>
                  {customerName || 'Valued Customer'}
                </Text>
              </View>
              <View style={styles.metaRow}>
                <Text style={styles.metaLabel}>Payment</Text>
                <Text style={styles.metaValue}>{paymentMethod}</Text>
              </View>
            </View>

            <View style={styles.thinDivider} />

            {/* Line Items */}
            <View style={styles.itemsSection}>
              <View style={styles.itemHeaderRow}>
                <Text style={styles.itemHeaderCol}>ITEM</Text>
                <Text style={styles.itemHeaderColRight}>AMOUNT</Text>
              </View>

              {items.map((item) => (
                <View key={item.id} style={styles.itemLine}>
                  <View style={styles.itemLeft}>
                    <Text style={styles.itemName}>{item.name}</Text>
                    <Text style={styles.itemQty}>
                      {item.qty} × ₦{item.unitPriceNaira.toLocaleString('en-NG')}
                    </Text>
                  </View>
                  <Text style={styles.itemAmount}>
                    ₦{(item.qty * item.unitPriceNaira).toLocaleString('en-NG')}
                  </Text>
                </View>
              ))}

              {deliveryFeeNaira > 0 ? (
                <View style={styles.summaryLine}>
                  <Text style={styles.summaryLabel}>Delivery Fee</Text>
                  <Text style={styles.summaryVal}>
                    ₦{deliveryFeeNaira.toLocaleString('en-NG')}
                  </Text>
                </View>
              ) : null}

              {discountNaira > 0 ? (
                <View style={styles.summaryLine}>
                  <Text style={styles.summaryLabel}>Discount</Text>
                  <Text style={[styles.summaryVal, { color: '#16A34A' }]}>
                    -₦{discountNaira.toLocaleString('en-NG')}
                  </Text>
                </View>
              ) : null}
            </View>

            {/* Total Box */}
            <View
              style={[
                styles.totalBox,
                { backgroundColor: `${brand.accentColor}14` },
              ]}>
              <Text style={styles.totalLabel}>
                {status === 'PAID' ? 'TOTAL PAID' : 'TOTAL DUE'}
              </Text>
              <Text style={[styles.totalValue, { color: brand.accentColor }]}>
                ₦{total.toLocaleString('en-NG')}
              </Text>
            </View>

            {/* Footer */}
            <View style={styles.receiptFooter}>
              <Text style={styles.footerThanks}>
                Thank you for your patronage!
              </Text>
              <Text style={styles.footerStamp}>
                Official Digital Receipt • {brand.businessName}
              </Text>
            </View>
          </View>

          {/* Share & Insert Buttons */}
          <View style={styles.shareActions}>
            <Pressable
              onPress={() => void handleShareImage()}
              disabled={isExporting || items.length === 0}
              style={({ pressed }) => [
                styles.primaryShareBtn,
                {
                  backgroundColor: brand.accentColor,
                  opacity: pressed || isExporting ? 0.85 : 1,
                },
              ]}>
              {isExporting ? (
                <ActivityIndicator color="#FFFFFF" size="small" />
              ) : (
                <MaterialCommunityIcons
                  name="share-variant"
                  size={18}
                  color="#FFFFFF"
                />
              )}
              <Text style={styles.primaryShareText}>
                Share Receipt Image (WhatsApp / Social)
              </Text>
            </Pressable>

            <View style={styles.secondaryShareRow}>
              <Pressable
                onPress={() => void handleShareWhatsAppText()}
                style={[
                  styles.secondaryShareBtn,
                  { backgroundColor: '#25D366' },
                ]}>
                <MaterialCommunityIcons
                  name="whatsapp"
                  size={17}
                  color="#FFFFFF"
                />
                <Text style={styles.whatsappBtnText}>WhatsApp Text</Text>
              </Pressable>

              <Pressable
                onPress={() => {
                  onInsertToChat(receiptText);
                  onBackToKeyboard();
                }}
                style={[
                  styles.secondaryShareBtn,
                  {
                    backgroundColor: palette.cardBg,
                    borderColor: palette.border,
                    borderWidth: 1,
                  },
                ]}>
                <MaterialCommunityIcons
                  name="message-reply-text-outline"
                  size={17}
                  color={palette.accent}
                />
                <Text
                  style={[styles.chatBtnText, { color: palette.textPrimary }]}>
                  Send to Chat
                </Text>
              </Pressable>
            </View>
          </View>
        </ScrollView>
      ) : (
        <ScrollView
          contentContainerStyle={styles.scroll}
          showsVerticalScrollIndicator={false}>
          {/* Business Logo & Branding */}
          <View
            style={[
              styles.editCard,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            <Text style={[styles.editHeading, { color: palette.textPrimary }]}>
              Business Logo & Branding
            </Text>

            <View style={styles.logoUploadRow}>
              {brand.logoUri ? (
                <Image
                  source={{ uri: brand.logoUri }}
                  style={styles.logoPreviewSmall}
                />
              ) : (
                <View
                  style={[
                    styles.logoPreviewSmall,
                    {
                      backgroundColor: `${brand.accentColor}20`,
                      alignItems: 'center',
                      justifyContent: 'center',
                    },
                  ]}>
                  <MaterialCommunityIcons
                    name="storefront-outline"
                    size={26}
                    color={brand.accentColor}
                  />
                </View>
              )}

              <View style={styles.logoButtonsCol}>
                <Pressable
                  onPress={() => void handlePickLogo()}
                  style={[
                    styles.uploadBtn,
                    { backgroundColor: brand.accentColor },
                  ]}>
                  <MaterialCommunityIcons
                    name="image-plus"
                    size={16}
                    color="#FFFFFF"
                  />
                  <Text style={styles.uploadBtnText}>Upload Logo</Text>
                </Pressable>

                {brand.logoUri ? (
                  <Pressable
                    onPress={() => updateBrand({ logoUri: null })}
                    style={[
                      styles.removeLogoBtn,
                      { borderColor: palette.border },
                    ]}>
                    <Text style={{ color: palette.danger, fontSize: 12, fontWeight: '600' }}>
                      Remove Logo
                    </Text>
                  </Pressable>
                ) : null}
              </View>
            </View>

            <TextInput
              value={brand.businessName}
              onChangeText={(t) => updateBrand({ businessName: t })}
              placeholder="Business Name"
              placeholderTextColor={palette.textMuted}
              style={[
                styles.input,
                {
                  backgroundColor: palette.inputBg,
                  borderColor: palette.border,
                  color: palette.textPrimary,
                },
              ]}
            />
            <TextInput
              value={brand.tagline}
              onChangeText={(t) => updateBrand({ tagline: t })}
              placeholder="Tagline or Address"
              placeholderTextColor={palette.textMuted}
              style={[
                styles.input,
                {
                  backgroundColor: palette.inputBg,
                  borderColor: palette.border,
                  color: palette.textPrimary,
                },
              ]}
            />
            <TextInput
              value={brand.phone}
              onChangeText={(t) => updateBrand({ phone: t })}
              placeholder="Business Phone / WhatsApp"
              placeholderTextColor={palette.textMuted}
              style={[
                styles.input,
                {
                  backgroundColor: palette.inputBg,
                  borderColor: palette.border,
                  color: palette.textPrimary,
                },
              ]}
            />

            <Text style={[styles.subLabel, { color: palette.textMuted }]}>
              Brand Color
            </Text>
            <View style={styles.swatchRow}>
              {RECEIPT_ACCENT_COLORS.map((c) => (
                <Pressable
                  key={c}
                  onPress={() => {
                    updateBrand({ accentColor: c });
                    setHexInput(c);
                  }}
                  style={[
                    styles.swatch,
                    { backgroundColor: c },
                    brand.accentColor === c && styles.swatchActive,
                  ]}
                />
              ))}
              <Pressable
                onPress={() => setShowColorPicker((prev) => !prev)}
                style={[
                  styles.customColorBtn,
                  {
                    borderColor: showColorPicker ? brand.accentColor : palette.border,
                    backgroundColor: palette.inputBg,
                  },
                ]}>
                <MaterialCommunityIcons
                  name="eyedropper-variant"
                  size={15}
                  color={brand.accentColor}
                />
                <Text
                  style={{
                    color: palette.textPrimary,
                    fontSize: 11.5,
                    fontWeight: '700',
                  }}>
                  Picker
                </Text>
              </Pressable>
            </View>

            {showColorPicker ? (
              <View
                style={[
                  styles.pickerBox,
                  {
                    backgroundColor: palette.inputBg,
                    borderColor: palette.border,
                  },
                ]}>
                <View style={styles.spectrumGrid}>
                  {SPECTRUM_COLORS.map((hex) => (
                    <Pressable
                      key={hex}
                      onPress={() => {
                        updateBrand({ accentColor: hex });
                        setHexInput(hex);
                      }}
                      style={[
                        styles.spectrumCell,
                        { backgroundColor: hex },
                        brand.accentColor.toUpperCase() === hex.toUpperCase() &&
                          styles.swatchActive,
                      ]}
                    />
                  ))}
                </View>

                <View style={styles.hexRow}>
                  <View
                    style={[
                      styles.hexPreview,
                      {
                        backgroundColor: /^#[0-9A-Fa-f]{6}$/.test(hexInput.trim())
                          ? hexInput.trim()
                          : brand.accentColor,
                      },
                    ]}
                  />
                  <TextInput
                    value={hexInput}
                    onChangeText={setHexInput}
                    placeholder="#25C16F"
                    placeholderTextColor={palette.textMuted}
                    autoCapitalize="characters"
                    maxLength={7}
                    style={[
                      styles.input,
                      {
                        flex: 1,
                        backgroundColor: palette.cardBg,
                        borderColor: palette.border,
                        color: palette.textPrimary,
                      },
                    ]}
                  />
                  <Pressable
                    onPress={() => {
                      const candidate = hexInput.trim().startsWith('#')
                        ? hexInput.trim()
                        : `#${hexInput.trim()}`;
                      if (/^#[0-9A-Fa-f]{6}$/.test(candidate)) {
                        updateBrand({ accentColor: candidate.toUpperCase() });
                        setHexInput(candidate.toUpperCase());
                      } else {
                        Alert.alert(
                          'Invalid Hex',
                          'Enter a 6-digit hex color like #25C16F.',
                        );
                      }
                    }}
                    style={[
                      styles.applyHexBtn,
                      { backgroundColor: brand.accentColor },
                    ]}>
                    <Text style={{ color: '#FFFFFF', fontSize: 12, fontWeight: '700' }}>
                      Apply
                    </Text>
                  </Pressable>
                </View>
              </View>
            ) : null}
          </View>

          {/* Order & Customer Details */}
          <View
            style={[
              styles.editCard,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            <Text style={[styles.editHeading, { color: palette.textPrimary }]}>
              Customer & Payment
            </Text>
            <TextInput
              value={customerName}
              onChangeText={setCustomerName}
              placeholder="Customer Name"
              placeholderTextColor={palette.textMuted}
              style={[
                styles.input,
                {
                  backgroundColor: palette.inputBg,
                  borderColor: palette.border,
                  color: palette.textPrimary,
                },
              ]}
            />

            <View style={styles.chipRow}>
              {PAYMENT_METHODS.map((pm) => {
                const active = pm === paymentMethod;
                return (
                  <Pressable
                    key={pm}
                    onPress={() => setPaymentMethod(pm)}
                    style={[
                      styles.smallChip,
                      {
                        backgroundColor: active
                          ? brand.accentColor
                          : palette.inputBg,
                        borderColor: active
                          ? brand.accentColor
                          : palette.border,
                      },
                    ]}>
                    <Text
                      style={{
                        color: active ? '#FFFFFF' : palette.textPrimary,
                        fontSize: 12,
                        fontWeight: '600',
                      }}>
                      {pm}
                    </Text>
                  </Pressable>
                );
              })}
            </View>

            <View style={styles.chipRow}>
              {(['PAID', 'PENDING'] as const).map((st) => {
                const active = st === status;
                return (
                  <Pressable
                    key={st}
                    onPress={() => setStatus(st)}
                    style={[
                      styles.smallChip,
                      {
                        backgroundColor: active
                          ? brand.accentColor
                          : palette.inputBg,
                        borderColor: active
                          ? brand.accentColor
                          : palette.border,
                      },
                    ]}>
                    <Text
                      style={{
                        color: active ? '#FFFFFF' : palette.textPrimary,
                        fontSize: 12,
                        fontWeight: '700',
                      }}>
                      {st}
                    </Text>
                  </Pressable>
                );
              })}
            </View>

            <View style={styles.twoColInputs}>
              <TextInput
                value={deliveryFeeText}
                onChangeText={setDeliveryFeeText}
                keyboardType="numeric"
                placeholder="Delivery (₦)"
                placeholderTextColor={palette.textMuted}
                style={[
                  styles.input,
                  styles.halfInput,
                  {
                    backgroundColor: palette.inputBg,
                    borderColor: palette.border,
                    color: palette.textPrimary,
                  },
                ]}
              />
              <TextInput
                value={discountText}
                onChangeText={setDiscountText}
                keyboardType="numeric"
                placeholder="Discount (₦)"
                placeholderTextColor={palette.textMuted}
                style={[
                  styles.input,
                  styles.halfInput,
                  {
                    backgroundColor: palette.inputBg,
                    borderColor: palette.border,
                    color: palette.textPrimary,
                  },
                ]}
              />
            </View>
          </View>

          {/* Items Editor */}
          <View
            style={[
              styles.editCard,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            <Text style={[styles.editHeading, { color: palette.textPrimary }]}>
              Receipt Items
            </Text>

            <ScrollView
              horizontal
              showsHorizontalScrollIndicator={false}
              contentContainerStyle={styles.prodQuickRow}>
              {products.map((p) => (
                <Pressable
                  key={p.id}
                  onPress={() => handleAddProductItem(p)}
                  style={[
                    styles.prodQuickChip,
                    {
                      backgroundColor: palette.inputBg,
                      borderColor: palette.border,
                    },
                  ]}>
                  <Text
                    style={{
                      color: palette.textPrimary,
                      fontSize: 11.5,
                      fontWeight: '600',
                    }}>
                    + {p.name}
                  </Text>
                </Pressable>
              ))}
            </ScrollView>

            {items.map((item) => (
              <View
                key={item.id}
                style={[
                  styles.editItemRow,
                  { borderColor: palette.border, backgroundColor: palette.inputBg },
                ]}>
                <View style={styles.editItemInfo}>
                  <Text
                    numberOfLines={1}
                    style={[styles.editItemName, { color: palette.textPrimary }]}>
                    {item.name}
                  </Text>
                  <Text style={{ color: brand.accentColor, fontSize: 12, fontWeight: '700' }}>
                    ₦{item.unitPriceNaira.toLocaleString('en-NG')}
                  </Text>
                </View>

                <View style={styles.qtyControls}>
                  <Pressable
                    onPress={() => updateItemQty(item.id, -1)}
                    style={[styles.qtyBtn, { backgroundColor: palette.cardBg }]}>
                    <Text style={{ color: palette.textPrimary, fontWeight: '800' }}>
                      −
                    </Text>
                  </Pressable>
                  <Text style={[styles.qtyText, { color: palette.textPrimary }]}>
                    {item.qty}
                  </Text>
                  <Pressable
                    onPress={() => updateItemQty(item.id, 1)}
                    style={[styles.qtyBtn, { backgroundColor: palette.cardBg }]}>
                    <Text style={{ color: palette.textPrimary, fontWeight: '800' }}>
                      +
                    </Text>
                  </Pressable>
                </View>
              </View>
            ))}

            <View style={styles.twoColInputs}>
              <TextInput
                value={customItemName}
                onChangeText={setCustomItemName}
                placeholder="Custom item name"
                placeholderTextColor={palette.textMuted}
                style={[
                  styles.input,
                  {
                    flex: 1.4,
                    backgroundColor: palette.inputBg,
                    borderColor: palette.border,
                    color: palette.textPrimary,
                  },
                ]}
              />
              <TextInput
                value={customItemPrice}
                onChangeText={setCustomItemPrice}
                keyboardType="numeric"
                placeholder="Price ₦"
                placeholderTextColor={palette.textMuted}
                style={[
                  styles.input,
                  {
                    flex: 1,
                    backgroundColor: palette.inputBg,
                    borderColor: palette.border,
                    color: palette.textPrimary,
                  },
                ]}
              />
            </View>

            <Pressable
              onPress={handleAddCustomItem}
              style={[
                styles.addCustomBtn,
                { backgroundColor: brand.accentColor },
              ]}>
              <Text style={{ color: '#FFFFFF', fontSize: 12.5, fontWeight: '700' }}>
                + Add Custom Item
              </Text>
            </Pressable>
          </View>

          <Pressable
            onPress={() => setTab('preview')}
            style={[
              styles.primaryShareBtn,
              { backgroundColor: brand.accentColor },
            ]}>
            <Text style={styles.primaryShareText}>View Updated Receipt</Text>
          </Pressable>
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    width: '100%',
  },
  tabBar: {
    flexDirection: 'row',
    paddingHorizontal: 12,
    paddingVertical: 8,
    gap: 8,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  tabPill: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 9,
    borderRadius: 10,
  },
  tabText: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  scroll: {
    padding: 14,
    gap: 14,
    paddingBottom: 32,
  },
  receiptPaper: {
    backgroundColor: '#FFFFFF',
    borderRadius: 16,
    overflow: 'hidden',
    shadowColor: '#000',
    shadowOffset: { width: 0, height: 3 },
    shadowOpacity: 0.1,
    shadowRadius: 8,
    elevation: 3,
  },
  topStrip: {
    height: 7,
    width: '100%',
  },
  receiptHeader: {
    alignItems: 'center',
    paddingTop: 18,
    paddingHorizontal: 16,
    paddingBottom: 14,
    gap: 4,
  },
  logoImage: {
    width: 60,
    height: 60,
    borderRadius: 14,
    marginBottom: 4,
  },
  logoFallback: {
    width: 60,
    height: 60,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 4,
  },
  logoInitials: {
    fontSize: 22,
    fontWeight: '900',
  },
  bizName: {
    fontSize: 18,
    fontWeight: '800',
    color: '#111827',
    textAlign: 'center',
  },
  bizTagline: {
    fontSize: 12,
    color: '#6B7280',
    textAlign: 'center',
  },
  bizPhone: {
    fontSize: 11.5,
    color: '#4B5563',
    fontWeight: '600',
  },
  statusBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 12,
    marginTop: 6,
  },
  statusBadgeText: {
    fontSize: 11,
    fontWeight: '800',
    letterSpacing: 0.4,
  },
  perforatedRow: {
    flexDirection: 'row',
    alignItems: 'center',
    height: 20,
  },
  notchLeft: {
    width: 12,
    height: 20,
    borderTopRightRadius: 10,
    borderBottomRightRadius: 10,
  },
  notchRight: {
    width: 12,
    height: 20,
    borderTopLeftRadius: 10,
    borderBottomLeftRadius: 10,
  },
  dashedLine: {
    flex: 1,
    height: 1,
    borderWidth: 1,
    borderStyle: 'dashed',
    borderColor: '#D1D5DB',
    marginHorizontal: 6,
  },
  metaGrid: {
    paddingHorizontal: 18,
    paddingVertical: 10,
    gap: 6,
  },
  metaRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  metaLabel: {
    fontSize: 12,
    color: '#6B7280',
  },
  metaValue: {
    fontSize: 12,
    fontWeight: '700',
    color: '#1F2937',
  },
  thinDivider: {
    height: 1,
    backgroundColor: '#F3F4F6',
    marginHorizontal: 18,
  },
  itemsSection: {
    paddingHorizontal: 18,
    paddingVertical: 12,
    gap: 8,
  },
  itemHeaderRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  itemHeaderCol: {
    fontSize: 10.5,
    fontWeight: '800',
    color: '#9CA3AF',
    letterSpacing: 0.6,
  },
  itemHeaderColRight: {
    fontSize: 10.5,
    fontWeight: '800',
    color: '#9CA3AF',
    letterSpacing: 0.6,
  },
  itemLine: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  itemLeft: {
    flex: 1,
    gap: 1,
  },
  itemName: {
    fontSize: 13.5,
    fontWeight: '700',
    color: '#111827',
  },
  itemQty: {
    fontSize: 11.5,
    color: '#6B7280',
  },
  itemAmount: {
    fontSize: 13.5,
    fontWeight: '700',
    color: '#111827',
  },
  summaryLine: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    paddingTop: 2,
  },
  summaryLabel: {
    fontSize: 12,
    color: '#6B7280',
  },
  summaryVal: {
    fontSize: 12,
    fontWeight: '600',
    color: '#374151',
  },
  totalBox: {
    marginHorizontal: 18,
    paddingHorizontal: 14,
    paddingVertical: 12,
    borderRadius: 12,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  totalLabel: {
    fontSize: 12.5,
    fontWeight: '800',
    color: '#374151',
    letterSpacing: 0.5,
  },
  totalValue: {
    fontSize: 20,
    fontWeight: '900',
  },
  receiptFooter: {
    alignItems: 'center',
    paddingVertical: 14,
    paddingHorizontal: 16,
    gap: 2,
  },
  footerThanks: {
    fontSize: 12.5,
    fontWeight: '700',
    color: '#374151',
  },
  footerStamp: {
    fontSize: 10.5,
    color: '#9CA3AF',
  },
  shareActions: {
    gap: 9,
  },
  primaryShareBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    paddingVertical: 13,
    borderRadius: 11,
  },
  primaryShareText: {
    color: '#FFFFFF',
    fontSize: 13.5,
    fontWeight: '800',
  },
  secondaryShareRow: {
    flexDirection: 'row',
    gap: 9,
  },
  secondaryShareBtn: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 11,
    borderRadius: 10,
  },
  whatsappBtnText: {
    color: '#FFFFFF',
    fontSize: 13,
    fontWeight: '700',
  },
  chatBtnText: {
    fontSize: 13,
    fontWeight: '700',
  },
  editCard: {
    borderRadius: 12,
    borderWidth: 1,
    padding: 12,
    gap: 10,
  },
  editHeading: {
    fontSize: 14,
    fontWeight: '800',
  },
  logoUploadRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  logoPreviewSmall: {
    width: 58,
    height: 58,
    borderRadius: 12,
  },
  logoButtonsCol: {
    flex: 1,
    gap: 6,
  },
  uploadBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 9,
    borderRadius: 9,
  },
  uploadBtnText: {
    color: '#FFFFFF',
    fontSize: 12.5,
    fontWeight: '700',
  },
  removeLogoBtn: {
    alignItems: 'center',
    paddingVertical: 6,
    borderRadius: 8,
    borderWidth: 1,
  },
  input: {
    height: 40,
    borderRadius: 9,
    borderWidth: 1,
    paddingHorizontal: 10,
    fontSize: 13,
  },
  subLabel: {
    fontSize: 11.5,
    fontWeight: '600',
  },
  swatchRow: {
    flexDirection: 'row',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: 9,
  },
  swatch: {
    width: 28,
    height: 28,
    borderRadius: 14,
  },
  customColorBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 10,
    height: 28,
    borderRadius: 14,
    borderWidth: 1,
  },
  pickerBox: {
    borderRadius: 10,
    borderWidth: 1,
    padding: 10,
    gap: 10,
  },
  spectrumGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 7,
  },
  spectrumCell: {
    width: 26,
    height: 26,
    borderRadius: 6,
  },
  hexRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  hexPreview: {
    width: 32,
    height: 32,
    borderRadius: 8,
  },
  applyHexBtn: {
    height: 40,
    paddingHorizontal: 14,
    borderRadius: 9,
    alignItems: 'center',
    justifyContent: 'center',
  },
  swatchActive: {
    borderWidth: 3,
    borderColor: '#FFFFFF',
    shadowColor: '#000',
    shadowOpacity: 0.3,
    shadowRadius: 3,
    elevation: 3,
  },
  chipRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 7,
  },
  smallChip: {
    paddingHorizontal: 11,
    paddingVertical: 6,
    borderRadius: 14,
    borderWidth: 1,
  },
  twoColInputs: {
    flexDirection: 'row',
    gap: 8,
  },
  halfInput: {
    flex: 1,
  },
  prodQuickRow: {
    gap: 7,
  },
  prodQuickChip: {
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 12,
    borderWidth: 1,
  },
  editItemRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    padding: 9,
    borderRadius: 9,
    borderWidth: 1,
    gap: 8,
  },
  editItemInfo: {
    flex: 1,
    gap: 2,
  },
  editItemName: {
    fontSize: 13,
    fontWeight: '600',
  },
  qtyControls: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  qtyBtn: {
    width: 28,
    height: 28,
    borderRadius: 7,
    alignItems: 'center',
    justifyContent: 'center',
  },
  qtyText: {
    fontSize: 13.5,
    fontWeight: '700',
    minWidth: 18,
    textAlign: 'center',
  },
  addCustomBtn: {
    paddingVertical: 9,
    borderRadius: 9,
    alignItems: 'center',
  },
});
