import AsyncStorage from '@react-native-async-storage/async-storage';

import { Product, ProductCategory } from '@/types/product';

const PRODUCTS_STORAGE_KEY = 'korakey_products_v1';

export const PRODUCT_CATEGORIES: ProductCategory[] = [
  'All',
  'Bags',
  'Accessories',
  'Footwear',
  'Electronics',
  'Fabrics',
];

/**
 * Local mock product catalogue.
 * Designed to mirror the companion vendor app's schema so it can later
 * sync with a shared SQLite/API store.
 */
export const MOCK_PRODUCTS: Product[] = [
  {
    id: 'prod-1',
    name: 'Premium Leather Handbag',
    priceNaira: 35000,
    category: 'Bags',
    availability: 'In Stock',
    stockCount: 14,
    description:
      'Handcrafted full-grain leather tote with reinforced stitching, zip closure, and detachable shoulder strap.',
    sku: 'BAG-PLH-001',
    iconName: 'bag-personal-outline',
    accentColor: '#25C16F',
    image: require('@/assets/images/mock/prod-handbag.png'),
    variants: ['Black', 'Tan', 'Espresso'],
  },
  {
    id: 'prod-2',
    name: "Men's Wristwatch",
    priceNaira: 18500,
    category: 'Accessories',
    availability: 'In Stock',
    stockCount: 9,
    description:
      'Classic stainless steel chronograph wristwatch with water-resistant casing and gift box.',
    sku: 'ACC-MWW-002',
    iconName: 'watch',
    accentColor: '#0EA5E9',
    image: require('@/assets/images/mock/prod-watch.png'),
    variants: ['Silver/Black', 'Gold/Brown'],
  },
  {
    id: 'prod-3',
    name: "Women's Sneakers",
    priceNaira: 42000,
    category: 'Footwear',
    availability: 'Low Stock',
    stockCount: 3,
    description:
      'Breathable cushioned everyday sneakers with non-slip sole. Sizes EU 37–42 available.',
    sku: 'FTW-WSN-003',
    iconName: 'shoe-sneaker',
    accentColor: '#F59E0B',
    image: require('@/assets/images/mock/prod-sneakers.png'),
    variants: ['White/Emerald', 'Cream'],
  },
  {
    id: 'prod-4',
    name: 'Wireless Earbuds',
    priceNaira: 15000,
    category: 'Electronics',
    availability: 'In Stock',
    stockCount: 22,
    description:
      'Bluetooth 5.3 earbuds with active noise reduction, 24h charging case, and USB-C fast charge.',
    sku: 'ELC-WEB-004',
    iconName: 'headphones',
    accentColor: '#8B5CF6',
    image: require('@/assets/images/mock/prod-earbuds.jpg'),
    variants: ['Matte Black', 'Pearl White'],
  },
  {
    id: 'prod-5',
    name: 'Ankara Fabric',
    priceNaira: 12000,
    category: 'Fabrics',
    availability: 'In Stock',
    stockCount: 30,
    description:
      '6 yards 100% cotton wax print Ankara fabric — vibrant colourfast pattern ideal for occasions.',
    sku: 'FAB-ANK-005',
    iconName: 'texture-box',
    accentColor: '#EC4899',
    image: require('@/assets/images/mock/prod-ankara.jpg'),
    variants: ['Emerald Gold', 'Royal Indigo'],
  },
  {
    id: 'prod-6',
    name: 'Crossbody Sling Bag',
    priceNaira: 22000,
    category: 'Bags',
    availability: 'Out of Stock',
    stockCount: 0,
    description:
      'Compact unisex travel sling bag with anti-theft pocket and water-repellent finish.',
    sku: 'BAG-CSB-006',
    iconName: 'briefcase-outline',
    accentColor: '#64748B',
    image: require('@/assets/images/mock/prod-slingbag.png'),
    variants: ['Charcoal'],
  },
];

export function formatNaira(amount: number): string {
  return `₦${amount.toLocaleString('en-NG')}`;
}

export function formatProductDetails(product: Product): string {
  const status =
    product.availability === 'Out of Stock' ? 'Currently Out of Stock' : `${product.availability}`;
  return `${product.name} — ${formatNaira(product.priceNaira)}\n${product.description}\nStatus: ${status}`;
}

export function formatProductShare(product: Product): string {
  return `🛍️ *${product.name}*\n💰 Price: ${formatNaira(product.priceNaira)}\n📦 Status: ${product.availability}\n📝 ${product.description}\n\nReply to order now!`;
}

export function computeAvailability(stockCount: number): Product['availability'] {
  if (stockCount <= 0) return 'Out of Stock';
  if (stockCount <= 5) return 'Low Stock';
  return 'In Stock';
}

export async function loadProducts(): Promise<Product[]> {
  try {
    const raw = await AsyncStorage.getItem(PRODUCTS_STORAGE_KEY);
    if (!raw) return MOCK_PRODUCTS;
    const saved = JSON.parse(raw) as Product[];
    if (!Array.isArray(saved) || saved.length === 0) return MOCK_PRODUCTS;
    const builtInMap = new Map(MOCK_PRODUCTS.map((p) => [p.id, p]));
    // Re-attach local require() images for built-in products while preserving updated stockCount/availability
    const merged = saved.map((p) => {
      const builtIn = builtInMap.get(p.id);
      return builtIn ? { ...builtIn, ...p, image: builtIn.image } : p;
    });
    const mergedIds = new Set(merged.map((p) => p.id));
    const missingBuiltIns = MOCK_PRODUCTS.filter((p) => !mergedIds.has(p.id));
    return [...merged, ...missingBuiltIns];
  } catch {
    return MOCK_PRODUCTS;
  }
}

export async function saveCustomProducts(products: Product[]): Promise<void> {
  try {
    // Strip non-serializable require() image numbers; keep imageUri & stockCount
    const serializable = products.map(({ image: _img, ...rest }) => rest);
    await AsyncStorage.setItem(PRODUCTS_STORAGE_KEY, JSON.stringify(serializable));
  } catch {
    // Non-fatal
  }
}
