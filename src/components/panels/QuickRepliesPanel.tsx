import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useMemo, useState } from 'react';
import {
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import { SearchInput } from '@/components/common/SearchInput';
import { KeyboardPalette } from '@/constants/keyboardTheme';
import { QUICK_REPLY_CATEGORIES } from '@/services/quickRepliesService';
import { QuickReply, QuickReplyCategory } from '@/types/keyboard';

interface QuickRepliesPanelProps {
  palette: KeyboardPalette;
  panelHeight?: number;
  replies: QuickReply[];
  onInsertReply: (message: string) => void;
  onAddReply: (reply: Omit<QuickReply, 'id'>) => void;
  onUpdateReply: (reply: QuickReply) => void;
  onDeleteReply: (id: string) => void;
  onBackToKeyboard: () => void;
}

export function QuickRepliesPanel({
  palette,
  panelHeight,
  replies,
  onInsertReply,
  onAddReply,
  onUpdateReply,
  onDeleteReply,
  onBackToKeyboard,
}: QuickRepliesPanelProps) {
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState<QuickReplyCategory>('All');
  const [editingReply, setEditingReply] = useState<QuickReply | null>(null);
  const [isAdding, setIsAdding] = useState(false);

  const [formTitle, setFormTitle] = useState('');
  const [formMessage, setFormMessage] = useState('');
  const [formCategory, setFormCategory] =
    useState<Exclude<QuickReplyCategory, 'All'>>('Sales');

  const filteredReplies = useMemo(() => {
    const q = search.trim().toLowerCase();
    return replies.filter((r) => {
      const matchesCat = category === 'All' || r.category === category;
      const matchesQuery =
        !q ||
        r.title.toLowerCase().includes(q) ||
        r.message.toLowerCase().includes(q);
      return matchesCat && matchesQuery;
    });
  }, [replies, category, search]);

  const startAdd = () => {
    setEditingReply(null);
    setFormTitle('');
    setFormMessage('');
    setFormCategory('Sales');
    setIsAdding(true);
  };

  const startEdit = (reply: QuickReply) => {
    setIsAdding(false);
    setEditingReply(reply);
    setFormTitle(reply.title);
    setFormMessage(reply.message);
    setFormCategory(reply.category);
  };

  const cancelForm = () => {
    setIsAdding(false);
    setEditingReply(null);
  };

  const saveForm = () => {
    const trimmedMsg = formMessage.trim();
    if (!trimmedMsg) return;
    const trimmedTitle = formTitle.trim() || trimmedMsg.slice(0, 24);

    if (editingReply) {
      onUpdateReply({
        ...editingReply,
        title: trimmedTitle,
        message: trimmedMsg,
        category: formCategory,
      });
    } else {
      onAddReply({
        title: trimmedTitle,
        message: trimmedMsg,
        category: formCategory,
      });
    }
    cancelForm();
  };

  if (isAdding || editingReply) {
    return (
      <View style={[styles.container, { height: panelHeight, backgroundColor: palette.keyboardBg }]}>
        <PanelHeader
          title={editingReply ? 'Edit Quick Reply' : 'New Quick Reply'}
          palette={palette}
          onBack={cancelForm}
        />

        <ScrollView
          contentContainerStyle={styles.formContent}
          showsVerticalScrollIndicator={false}>
          <TextInput
            value={formTitle}
            onChangeText={setFormTitle}
            placeholder="Short title (e.g. Delivery Fee)"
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
            value={formMessage}
            onChangeText={setFormMessage}
            placeholder="Reply message text..."
            placeholderTextColor={palette.textMuted}
            multiline
            numberOfLines={3}
            style={[
              styles.input,
              styles.multiline,
              {
                backgroundColor: palette.inputBg,
                borderColor: palette.border,
                color: palette.textPrimary,
              },
            ]}
          />

          <ScrollView
            horizontal
            showsHorizontalScrollIndicator={false}
            contentContainerStyle={styles.categoryList}>
            {QUICK_REPLY_CATEGORIES.filter(
              (c): c is Exclude<QuickReplyCategory, 'All'> => c !== 'All',
            ).map((cat) => {
              const active = formCategory === cat;
              return (
                <Pressable
                  key={cat}
                  onPress={() => setFormCategory(cat)}
                  style={[
                    styles.catChip,
                    {
                      backgroundColor: active ? palette.accent : palette.cardBg,
                      borderColor: active ? palette.accent : palette.border,
                    },
                  ]}>
                  <Text
                    style={[
                      styles.catChipText,
                      {
                        color: active
                          ? palette.accentText
                          : palette.textSecondary,
                      },
                    ]}>
                    {cat}
                  </Text>
                </Pressable>
              );
            })}
          </ScrollView>

          <View style={styles.formButtons}>
            <Pressable
              onPress={cancelForm}
              style={[
                styles.formBtn,
                {
                  backgroundColor: palette.keyModifierBg,
                  borderColor: palette.border,
                  borderWidth: 1,
                },
              ]}>
              <Text style={[styles.formBtnText, { color: palette.textPrimary }]}>
                Cancel
              </Text>
            </Pressable>
            <Pressable
              onPress={saveForm}
              style={[styles.formBtn, { backgroundColor: palette.accent }]}>
              <Text style={[styles.formBtnText, { color: palette.accentText }]}>
                Save Reply
              </Text>
            </Pressable>
          </View>
        </ScrollView>
      </View>
    );
  }

  return (
    <View
      style={[
        styles.container,
        panelHeight ? { height: panelHeight } : { flex: 1 },
        { backgroundColor: palette.keyboardBg },
      ]}>
      <PanelHeader
        title="Quick Replies"
        subtitle={`${filteredReplies.length} templates`}
        palette={palette}
        onBack={onBackToKeyboard}
        rightAction={
          <Pressable
            onPress={startAdd}
            style={({ pressed }) => [
              styles.addBtn,
              {
                backgroundColor: pressed
                  ? palette.accentPressed
                  : palette.accentSoft,
              },
            ]}>
            <Text style={[styles.addBtnText, { color: palette.accent }]}>
              + Add
            </Text>
          </Pressable>
        }
      />

      <View style={styles.controls}>
        <SearchInput
          value={search}
          onChangeText={setSearch}
          placeholder="Search quick replies..."
          palette={palette}
        />

        <ScrollView
          horizontal
          showsHorizontalScrollIndicator={false}
          contentContainerStyle={styles.categoryList}>
          {QUICK_REPLY_CATEGORIES.map((cat) => {
            const active = cat === category;
            return (
              <Pressable
                key={cat}
                onPress={() => setCategory(cat)}
                style={[
                  styles.catChip,
                  {
                    backgroundColor: active ? palette.accent : palette.cardBg,
                    borderColor: active ? palette.accent : palette.border,
                  },
                ]}>
                <Text
                  style={[
                    styles.catChipText,
                    { color: active ? palette.accentText : palette.textSecondary },
                  ]}>
                  {cat}
                </Text>
              </Pressable>
            );
          })}
        </ScrollView>
      </View>

      <ScrollView
        contentContainerStyle={styles.list}
        showsVerticalScrollIndicator={false}>
        {filteredReplies.length === 0 ? (
          <Text style={[styles.emptyText, { color: palette.textMuted }]}>
            No replies match your search.
          </Text>
        ) : (
          filteredReplies.map((reply) => (
            <View
              key={reply.id}
              style={[
                styles.replyCard,
                { backgroundColor: palette.cardBg, borderColor: palette.border },
              ]}>
              <Pressable
                onPress={() => onInsertReply(reply.message)}
                style={styles.replyBody}>
                <View style={styles.replyTop}>
                  <Text style={[styles.replyTitle, { color: palette.textPrimary }]}>
                    {reply.title}
                  </Text>
                  <View
                    style={[
                      styles.catBadge,
                      { backgroundColor: palette.accentSoft },
                    ]}>
                    <Text style={[styles.catBadgeText, { color: palette.accent }]}>
                      {reply.category}
                    </Text>
                  </View>
                </View>
                <Text
                  numberOfLines={2}
                  style={[styles.replyMsg, { color: palette.textSecondary }]}>
                  {reply.message}
                </Text>
              </Pressable>

              <View style={styles.replyActions}>
                <Pressable
                  onPress={() => startEdit(reply)}
                  hitSlop={6}
                  accessibilityLabel="Edit reply"
                  style={styles.iconBtn}>
                  <MaterialCommunityIcons
                    name="pencil-outline"
                    size={16}
                    color={palette.textSecondary}
                  />
                </Pressable>
                <Pressable
                  onPress={() => onDeleteReply(reply.id)}
                  hitSlop={6}
                  accessibilityLabel="Delete reply"
                  style={styles.iconBtn}>
                  <MaterialCommunityIcons
                    name="trash-can-outline"
                    size={16}
                    color={palette.danger}
                  />
                </Pressable>
              </View>
            </View>
          ))
        )}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    width: '100%',
  },
  addBtn: {
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 7,
  },
  addBtnText: {
    fontSize: 12,
    fontWeight: '700',
  },
  controls: {
    paddingHorizontal: 10,
    paddingTop: 8,
    gap: 7,
  },
  categoryList: {
    gap: 6,
    paddingBottom: 2,
  },
  catChip: {
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 14,
    borderWidth: 1,
  },
  catChipText: {
    fontSize: 11.5,
    fontWeight: '600',
  },
  list: {
    padding: 10,
    gap: 7,
  },
  emptyText: {
    textAlign: 'center',
    paddingVertical: 24,
    fontSize: 13,
  },
  replyCard: {
    flexDirection: 'row',
    alignItems: 'center',
    padding: 10,
    borderRadius: 10,
    borderWidth: 1,
    gap: 8,
  },
  replyBody: {
    flex: 1,
    gap: 3,
  },
  replyTop: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 7,
  },
  replyTitle: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  catBadge: {
    paddingHorizontal: 6,
    paddingVertical: 1.5,
    borderRadius: 5,
  },
  catBadgeText: {
    fontSize: 10,
    fontWeight: '700',
  },
  replyMsg: {
    fontSize: 12,
    lineHeight: 16.5,
  },
  replyActions: {
    flexDirection: 'row',
    gap: 4,
  },
  iconBtn: {
    padding: 6,
  },
  formContent: {
    padding: 10,
    gap: 10,
  },
  input: {
    borderRadius: 9,
    borderWidth: 1,
    paddingHorizontal: 10,
    paddingVertical: 8,
    fontSize: 13,
  },
  multiline: {
    minHeight: 70,
    textAlignVertical: 'top',
  },
  formButtons: {
    flexDirection: 'row',
    gap: 10,
  },
  formBtn: {
    flex: 1,
    paddingVertical: 10,
    borderRadius: 9,
    alignItems: 'center',
  },
  formBtnText: {
    fontSize: 13,
    fontWeight: '700',
  },
});
