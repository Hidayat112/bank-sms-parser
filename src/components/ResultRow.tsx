import React from 'react';
import {Pressable, StyleSheet, Text, View} from 'react-native';
import type {ParsedResult} from '../types';

interface Props {
  result: ParsedResult;
  index: number;
  onPress: () => void;
}

function formatConfidence(confidence: number): string {
  return `${Math.round(confidence * 100)}% sure`;
}

function formatAmount(amount: number): string {
  return amount.toLocaleString('en-IN', {maximumFractionDigits: 2});
}

function formatExcludeReason(reason: string | null): string {
  return reason?.replaceAll('_', ' ') ?? 'UNKNOWN';
}

function initials(bank: string): string {
  return bank
    .split(/[\s/]+/)
    .filter(word => !['bank', 'of'].includes(word.toLowerCase()))
    .slice(0, 2)
    .map(word => word[0])
    .join('')
    .toUpperCase();
}

export function ResultRow({result, index, onPress}: Props) {
  const transaction = result.transaction;
  const includedTransaction = result.decision === 'INCLUDE' ? transaction : null;

  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`SMS ${index + 1}, ${result.decision}`}
      onPress={onPress}
      style={({pressed}) => [styles.row, !includedTransaction && styles.excludedRow, pressed && styles.pressed]}>
      {includedTransaction ? (
        <>
          <View style={styles.logo}>
            <Text style={styles.logoText}>{initials(includedTransaction.bank)}</Text>
          </View>
          <View style={styles.content}>
            <Text style={styles.primary} numberOfLines={1}>
              {includedTransaction.merchant ?? includedTransaction.bank}
            </Text>
            <Text style={styles.secondary} numberOfLines={1}>
              {includedTransaction.bank}
              {includedTransaction.cardLastFour ? `  ••${includedTransaction.cardLastFour}` : ''}
              {includedTransaction.date ? `  ·  ${includedTransaction.date}` : ''}
            </Text>
            <View style={styles.metaRow}>
              <View style={[styles.typeChip, includedTransaction.type === 'REFUND' && styles.refundChip]}>
                <Text style={[styles.typeText, includedTransaction.type === 'REFUND' && styles.refundText]}>
                  {includedTransaction.type}
                </Text>
              </View>
              <Text style={styles.confidence}>{formatConfidence(result.confidence)}</Text>
            </View>
          </View>
          <View style={styles.amountColumn}>
            <Text style={[styles.rowAmount, includedTransaction.type === 'REFUND' && styles.refundAmount]}>
              {includedTransaction.type === 'REFUND' ? '+' : '−'}
              {formatAmount(includedTransaction.amount)}
            </Text>
            <Text style={styles.currency}>{includedTransaction.currency}</Text>
          </View>
        </>
      ) : (
        <>
          <View style={styles.excludedIcon}>
            <Text style={styles.excludedIconText}>×</Text>
          </View>
          <View style={styles.content}>
            <View style={styles.excludedHeader}>
              <Text style={styles.messageNumber}>MESSAGE {String(index + 1).padStart(2, '0')}</Text>
              <View style={styles.reasonChip}>
                <Text style={styles.reasonText}>{formatExcludeReason(result.excludeReason)}</Text>
              </View>
            </View>
            <Text style={styles.preview} numberOfLines={2}>
              {result.rawSms}
            </Text>
            <Text style={styles.confidence}>{formatConfidence(result.confidence)}</Text>
          </View>
        </>
      )}
      <Text style={styles.chevron}>›</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: {
    marginHorizontal: 20,
    marginBottom: 10,
    padding: 14,
    minHeight: 94,
    backgroundColor: '#FFFFFF',
    borderRadius: 18,
    borderWidth: 1,
    borderColor: '#E5EDF4',
    flexDirection: 'row',
    alignItems: 'center',
  },
  excludedRow: {backgroundColor: '#F8FAFC', borderColor: '#EDF1F5'},
  pressed: {opacity: 0.72, transform: [{scale: 0.99}]},
  logo: {
    width: 44,
    height: 44,
    borderRadius: 14,
    backgroundColor: '#DDF7F2',
    alignItems: 'center',
    justifyContent: 'center',
  },
  logoText: {color: '#087F6C', fontWeight: '900', fontSize: 15},
  excludedIcon: {
    width: 34,
    height: 34,
    borderRadius: 12,
    backgroundColor: '#E9EEF3',
    alignItems: 'center',
    justifyContent: 'center',
  },
  excludedIconText: {fontSize: 22, lineHeight: 24, color: '#7B8C9D'},
  content: {flex: 1, marginLeft: 12},
  primary: {fontSize: 15, fontWeight: '800', color: '#102A43'},
  secondary: {fontSize: 11, color: '#718096', marginTop: 4},
  metaRow: {flexDirection: 'row', alignItems: 'center', marginTop: 8},
  typeChip: {backgroundColor: '#EAF0F6', borderRadius: 6, paddingHorizontal: 6, paddingVertical: 3},
  typeText: {fontSize: 9, color: '#52667A', fontWeight: '800'},
  refundChip: {backgroundColor: '#E6FFFA'},
  refundText: {color: '#087F6C'},
  confidence: {fontSize: 10, color: '#8A9AAA', marginLeft: 8},
  amountColumn: {alignItems: 'flex-end', marginLeft: 8},
  rowAmount: {fontSize: 15, fontWeight: '800', color: '#102A43'},
  refundAmount: {color: '#087F6C'},
  currency: {fontSize: 10, color: '#8A9AAA', marginTop: 3},
  excludedHeader: {flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap'},
  messageNumber: {fontSize: 9, fontWeight: '800', letterSpacing: 0.8, color: '#8A9AAA'},
  reasonChip: {
    marginLeft: 7,
    paddingHorizontal: 7,
    paddingVertical: 3,
    borderRadius: 6,
    backgroundColor: '#E9EEF3',
    maxWidth: '75%',
  },
  reasonText: {fontSize: 8, fontWeight: '800', color: '#52667A'},
  preview: {fontSize: 12, lineHeight: 17, color: '#657789', marginTop: 7},
  chevron: {fontSize: 25, color: '#B8C4CF', marginLeft: 6},
});
