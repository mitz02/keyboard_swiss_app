import { ImageSourcePropType } from 'react-native';

export type ProductCategory =
  | 'All'
  | 'Bags'
  | 'Accessories'
  | 'Footwear'
  | 'Electronics'
  | 'Fabrics';

export type ProductAvailability = 'In Stock' | 'Low Stock' | 'Out of Stock';

export interface Product {
  id: string;
  name: string;
  priceNaira: number;
  category: Exclude<ProductCategory, 'All'>;
  availability: ProductAvailability;
  stockCount: number;
  description: string;
  sku: string;
  iconName: string;
  accentColor: string;
  image?: ImageSourcePropType;
  imageUri?: string;
  variants?: string[];
}
