import { createContext, useContext } from 'react';
import type { ComponentRef, RefObject } from 'react';
import type { View } from 'react-native';

import type { KeyPreviewRect } from './KeyPreview';

export interface KeyPreviewApi {
  containerRef: RefObject<ComponentRef<typeof View> | null>;
  show: (label: string, rect: KeyPreviewRect) => void;
}

export const KeyPreviewContext = createContext<KeyPreviewApi | null>(null);

export function useKeyPreview(): KeyPreviewApi | null {
  return useContext(KeyPreviewContext);
}
