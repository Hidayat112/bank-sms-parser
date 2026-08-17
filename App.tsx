import React, {useEffect, useState} from 'react';
import {
  ActivityIndicator,
  FlatList,
  Pressable,
  StatusBar,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {SafeAreaProvider, SafeAreaView} from 'react-native-safe-area-context';
import samples from './samples.json';
import {ResultModal} from './src/components/ResultModal';
import {ResultRow} from './src/components/ResultRow';
import {SummaryHeader} from './src/components/SummaryHeader';
import {parseSms} from './src/nativeSmsParser';
import type {ParsedResult, SmsSample} from './src/types';

const smsSamples = samples as SmsSample[];
const loadingMessage = {
  title: 'Reading transaction signals',
  body: 'The Kotlin parser is working locally.',
};
const errorMessage = {
  title: 'Parser unavailable',
  retry: 'Try again',
};

export default function App() {
  const [results, setResults] = useState<ParsedResult[]>([]);
  const [selectedResult, setSelectedResult] = useState<ParsedResult | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const runParser = async () => {
    setLoading(true);
    setError(null);
    try {
      const parsed = await parseSms(smsSamples.map(sample => sample.text));
      setResults(parsed);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Unable to parse messages.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    runParser();
  }, []);

  const renderContent = () => {
    if (loading) {
      return (
        <View style={styles.center}>
          <ActivityIndicator size="large" color="#0F9D8A" />
          <Text style={styles.loadingTitle}>{loadingMessage.title}</Text>
          <Text style={styles.loadingBody}>{loadingMessage.body}</Text>
        </View>
      );
    }

    if (error) {
      return (
        <View style={styles.center}>
          <View style={styles.errorIcon}>
            <Text style={styles.errorIconText}>!</Text>
          </View>
          <Text style={styles.errorTitle}>{errorMessage.title}</Text>
          <Text style={styles.errorBody}>{error}</Text>
          <Pressable onPress={runParser} style={styles.retry}>
            <Text style={styles.retryText}>{errorMessage.retry}</Text>
          </Pressable>
        </View>
      );
    }

    return (
      <FlatList
        data={results}
        keyExtractor={(_, index) => `${smsSamples[index]?.id ?? index}`}
        renderItem={({item, index}) => (
          <ResultRow result={item} index={index} onPress={() => setSelectedResult(item)} />
        )}
        ListHeaderComponent={
          <>
            <SummaryHeader results={results} />
            <View style={styles.sectionHeader}>
              <Text style={styles.sectionTitle}>All messages</Text>
              <Text style={styles.sectionCount}>{results.length} RESULTS</Text>
            </View>
          </>
        }
        ListFooterComponent={<Text style={styles.footer}>Parsed privately on this device</Text>}
        contentContainerStyle={styles.listContent}
        showsVerticalScrollIndicator={false}
      />
    );
  };

  return (
    <SafeAreaProvider>
      <StatusBar barStyle="dark-content" />
      <SafeAreaView style={styles.safeArea} edges={['top']}>
        {renderContent()}
        <ResultModal result={selectedResult} onClose={() => setSelectedResult(null)} />
      </SafeAreaView>
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({
  safeArea: {flex: 1, backgroundColor: '#F4F7FA'},
  listContent: {paddingBottom: 24},
  center: {flex: 1, alignItems: 'center', justifyContent: 'center', paddingHorizontal: 34},
  loadingTitle: {fontSize: 18, color: '#102A43', fontWeight: '800', marginTop: 18},
  loadingBody: {fontSize: 13, color: '#718096', marginTop: 5},
  errorIcon: {width: 54, height: 54, borderRadius: 18, backgroundColor: '#FEECEB', alignItems: 'center', justifyContent: 'center'},
  errorIconText: {fontSize: 27, fontWeight: '900', color: '#C0443E'},
  errorTitle: {fontSize: 20, color: '#102A43', fontWeight: '800', marginTop: 16},
  errorBody: {fontSize: 13, lineHeight: 19, color: '#718096', textAlign: 'center', marginTop: 7},
  retry: {marginTop: 18, backgroundColor: '#102A43', borderRadius: 12, paddingHorizontal: 20, paddingVertical: 11},
  retryText: {color: '#FFFFFF', fontWeight: '800'},
  sectionHeader: {flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', paddingHorizontal: 20, marginBottom: 10},
  sectionTitle: {fontSize: 17, color: '#102A43', fontWeight: '800'},
  sectionCount: {fontSize: 9, color: '#8A9AAA', fontWeight: '800', letterSpacing: 1},
  footer: {textAlign: 'center', color: '#9AA9B8', fontSize: 11, marginVertical: 10},
});
