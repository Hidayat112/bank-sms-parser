import React from 'react';
import {Modal, Pressable, ScrollView, StyleSheet, Text, View} from 'react-native';
import type {ParsedResult} from '../types';

interface Props {
  result: ParsedResult | null;
  onClose: () => void;
}

type FieldValue = string | number | null | undefined;
type ResultField = [string, FieldValue];

function buildFields(result: ParsedResult): ResultField[] {
  if (!result.transaction) {
    return [['Reason', result.excludeReason?.replaceAll('_', ' ')]];
  }

  const {transaction} = result;
  return [
    ['Bank', transaction.bank],
    ['Amount', `${transaction.currency} ${transaction.amount}`],
    ['Type', transaction.type],
    ['Card', transaction.cardLastFour ? `•••• ${transaction.cardLastFour}` : null],
    ['Merchant', transaction.merchant],
    ['Date', transaction.date],
  ];
}

export function ResultModal({result, onClose}: Props) {
  if (!result) {
    return null;
  }

  const fields = buildFields(result);
  const isIncluded = result.decision === 'INCLUDE';
  const decisionChipStyle = isIncluded ? styles.includeChip : styles.excludeChip;
  const decisionTextStyle = isIncluded ? styles.includeText : styles.excludeText;

  return (
    <Modal visible transparent animationType="slide" onRequestClose={onClose}>
      <View style={styles.backdrop}>
        <Pressable style={StyleSheet.absoluteFill} onPress={onClose} />
        <View style={styles.sheet}>
          <View style={styles.handle} />
          <View style={styles.header}>
            <View>
              <Text style={styles.eyebrow}>PARSER DECISION</Text>
              <Text style={styles.title}>Message details</Text>
            </View>
            <Pressable accessibilityRole="button" accessibilityLabel="Close details" onPress={onClose} style={styles.close}>
              <Text style={styles.closeText}>×</Text>
            </Pressable>
          </View>

          <ScrollView showsVerticalScrollIndicator={false}>
            <View style={styles.decisionRow}>
              <View style={[styles.decisionChip, decisionChipStyle]}>
                <Text style={[styles.decisionText, decisionTextStyle]}>
                  {result.decision}
                </Text>
              </View>
              <Text style={styles.score}>{Math.round(result.confidence * 100)}% confidence</Text>
            </View>

            <View style={styles.fields}>
              {fields.map(([label, value]) => (
                <View key={label} style={styles.field}>
                  <Text style={styles.fieldLabel}>{label}</Text>
                  <Text style={styles.fieldValue}>{value ?? 'Not available'}</Text>
                </View>
              ))}
            </View>

            <Text style={styles.rawLabel}>RAW SMS</Text>
            <View style={styles.rawCard}>
              <Text selectable style={styles.rawText}>{result.rawSms}</Text>
            </View>
          </ScrollView>
        </View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: {flex: 1, justifyContent: 'flex-end', backgroundColor: 'rgba(16, 42, 67, 0.48)'},
  sheet: {
    backgroundColor: '#F7FAFC',
    borderTopLeftRadius: 28,
    borderTopRightRadius: 28,
    paddingHorizontal: 20,
    paddingBottom: 28,
    maxHeight: '86%',
  },
  handle: {width: 42, height: 5, borderRadius: 3, backgroundColor: '#CBD5DF', alignSelf: 'center', marginTop: 10},
  header: {flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingVertical: 18},
  eyebrow: {fontSize: 9, letterSpacing: 1.5, fontWeight: '800', color: '#8A9AAA'},
  title: {fontSize: 23, fontWeight: '800', color: '#102A43', marginTop: 2},
  close: {width: 36, height: 36, borderRadius: 18, alignItems: 'center', justifyContent: 'center', backgroundColor: '#E8EEF4'},
  closeText: {fontSize: 24, lineHeight: 27, color: '#52667A'},
  decisionRow: {flexDirection: 'row', alignItems: 'center'},
  decisionChip: {paddingVertical: 7, paddingHorizontal: 11, borderRadius: 9},
  includeChip: {backgroundColor: '#DDF7F2'},
  excludeChip: {backgroundColor: '#E9EEF3'},
  decisionText: {fontSize: 10, fontWeight: '900', letterSpacing: 0.8},
  includeText: {color: '#087F6C'},
  excludeText: {color: '#52667A'},
  score: {fontSize: 12, color: '#718096', marginLeft: 10},
  fields: {marginTop: 14, backgroundColor: '#FFFFFF', borderRadius: 18, paddingHorizontal: 15},
  field: {paddingVertical: 12, borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: '#DFE7EE'},
  fieldLabel: {fontSize: 10, color: '#8A9AAA', textTransform: 'uppercase', letterSpacing: 0.7},
  fieldValue: {fontSize: 14, color: '#102A43', fontWeight: '700', marginTop: 3},
  rawLabel: {fontSize: 10, color: '#8A9AAA', fontWeight: '800', letterSpacing: 1.2, marginTop: 20, marginBottom: 7},
  rawCard: {backgroundColor: '#EAF0F6', borderRadius: 16, padding: 15, marginBottom: 20},
  rawText: {fontSize: 13, lineHeight: 20, color: '#40576C'},
});
