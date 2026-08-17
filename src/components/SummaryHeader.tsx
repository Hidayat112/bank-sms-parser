import React, {useMemo} from 'react';
import {StyleSheet, Text, View} from 'react-native';
import type {ParsedResult} from '../types';

interface Props {
  results: ParsedResult[];
}

const creditLikeTypes = new Set(['CREDIT', 'REFUND']);

function formatInr(value: number): string {
  return `₹${new Intl.NumberFormat('en-IN', {
    maximumFractionDigits: 2,
  }).format(value)}`;
}

function formatReason(reason: string): string {
  return reason.replaceAll('_', ' ');
}

export function SummaryHeader({results}: Props) {
  const summary = useMemo(() => {
    const nextSummary = results.reduce(
      (accumulator, result) => {
        if (result.decision === 'EXCLUDE') {
          accumulator.excluded += 1;
          const reason = result.excludeReason ?? 'UNKNOWN';
          accumulator.reasonCounts[reason] = (accumulator.reasonCounts[reason] ?? 0) + 1;
          return accumulator;
        }

        accumulator.included += 1;
        const transaction = result.transaction;
        if (!transaction || transaction.currency !== 'INR') {
          return accumulator;
        }

        if (transaction.type === 'DEBIT') {
          accumulator.debit += transaction.amount;
        }
        if (creditLikeTypes.has(transaction.type)) {
          accumulator.credit += transaction.amount;
        }

        return accumulator;
      },
      {
        included: 0,
        excluded: 0,
        debit: 0,
        credit: 0,
        reasonCounts: {} as Record<string, number>,
      },
    );

    const topReasons = Object.entries(nextSummary.reasonCounts)
      .sort((left, right) => right[1] - left[1])
      .slice(0, 3);

    return {
      included: nextSummary.included,
      excluded: nextSummary.excluded,
      debit: nextSummary.debit,
      credit: nextSummary.credit,
      topReasons,
    };
  }, [results]);

  return (
    <View style={styles.wrapper}>
      <View style={styles.titleRow}>
        <View>
          <Text style={styles.eyebrow}>APRIL 2026</Text>
          <Text style={styles.title}>Card activity</Text>
        </View>
        <View style={styles.localBadge}>
          <View style={styles.localDot} />
          <Text style={styles.localText}>ON-DEVICE</Text>
        </View>
      </View>

      <View style={styles.amountCard}>
        <Text style={styles.amountLabel}>INR card spend</Text>
        <Text style={styles.amount}>{formatInr(summary.debit)}</Text>
        <Text style={styles.refund}>Refunds & credits {formatInr(summary.credit)}</Text>
      </View>

      <View style={styles.metrics}>
        <View style={styles.metric}>
          <Text style={styles.metricValue}>{summary.included}</Text>
          <Text style={styles.metricLabel}>Included</Text>
        </View>
        <View style={styles.divider} />
        <View style={styles.metric}>
          <Text style={styles.metricValue}>{summary.excluded}</Text>
          <Text style={styles.metricLabel}>Excluded</Text>
        </View>
        <View style={styles.divider} />
        <View style={styles.metric}>
          <Text style={styles.metricValue}>{results.length}</Text>
          <Text style={styles.metricLabel}>Analysed</Text>
        </View>
      </View>

      {summary.topReasons.length > 0 && (
        <View style={styles.reasonRow}>
          <Text style={styles.reasonLabel}>Top exclusions</Text>
          <Text style={styles.reasonText} numberOfLines={2}>
            {summary.topReasons
              .map(([reason, count]) => `${formatReason(reason)} · ${count}`)
              .join('   ')}
          </Text>
        </View>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  wrapper: {paddingHorizontal: 20, paddingTop: 14, paddingBottom: 18},
  titleRow: {flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center'},
  eyebrow: {fontSize: 11, letterSpacing: 1.7, color: '#718096', fontWeight: '700'},
  title: {fontSize: 30, lineHeight: 38, color: '#102A43', fontWeight: '800'},
  localBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: '#E6FFFA',
    borderRadius: 20,
    paddingHorizontal: 10,
    paddingVertical: 7,
  },
  localDot: {width: 7, height: 7, borderRadius: 4, backgroundColor: '#0F9D8A', marginRight: 6},
  localText: {fontSize: 10, fontWeight: '800', color: '#087F6C', letterSpacing: 0.8},
  amountCard: {
    marginTop: 20,
    backgroundColor: '#102A43',
    borderRadius: 22,
    paddingHorizontal: 20,
    paddingVertical: 19,
  },
  amountLabel: {color: '#9FB3C8', fontSize: 12, fontWeight: '600'},
  amount: {color: '#FFFFFF', fontSize: 34, fontWeight: '800', marginTop: 3},
  refund: {color: '#5EEAD4', fontSize: 12, fontWeight: '700', marginTop: 6},
  metrics: {
    marginTop: 14,
    backgroundColor: '#FFFFFF',
    borderRadius: 18,
    flexDirection: 'row',
    paddingVertical: 15,
    borderWidth: 1,
    borderColor: '#E7EEF5',
  },
  metric: {flex: 1, alignItems: 'center'},
  metricValue: {fontSize: 20, fontWeight: '800', color: '#102A43'},
  metricLabel: {fontSize: 11, color: '#718096', marginTop: 2},
  divider: {width: 1, backgroundColor: '#E7EEF5'},
  reasonRow: {marginTop: 13},
  reasonLabel: {fontSize: 10, color: '#9AA9B8', fontWeight: '800', textTransform: 'uppercase'},
  reasonText: {fontSize: 11, lineHeight: 17, color: '#52667A', marginTop: 3},
});
