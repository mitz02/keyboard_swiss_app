import AsyncStorage from '@react-native-async-storage/async-storage';

import type { LearningSnapshot } from './predictionEngine';

const LEARNING_STORAGE_KEY = 'korakey_learning_state_v1';

export async function loadLearningSnapshot(): Promise<LearningSnapshot | null> {
  try {
    const raw = await AsyncStorage.getItem(LEARNING_STORAGE_KEY);
    if (!raw) return null;
    return JSON.parse(raw) as LearningSnapshot;
  } catch {
    return null;
  }
}

export async function saveLearningSnapshot(
  snapshot: LearningSnapshot,
): Promise<void> {
  try {
    await AsyncStorage.setItem(LEARNING_STORAGE_KEY, JSON.stringify(snapshot));
  } catch {
    // Non-fatal
  }
}

export async function clearLearningSnapshot(): Promise<void> {
  try {
    await AsyncStorage.removeItem(LEARNING_STORAGE_KEY);
  } catch {
    // Non-fatal
  }
}
