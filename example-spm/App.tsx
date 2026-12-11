import React, { useMemo, useState } from 'react';
import {
  Pressable,
  ScrollView,
  StatusBar,
  StyleSheet,
  Switch,
  Text,
  TextInput,
  TurboModuleRegistry,
  View,
} from 'react-native';
import JudoPay, {
  JudoAuthorization,
  JudoConfiguration,
  JudoTransactionMode,
  JudoTransactionType,
} from 'judokit-react-native';

/**
 * Minimal sample app that consumes judokit-react-native through Swift Package
 * Manager. Use it to check that the SPM integration builds and runs; the full
 * feature showcase lives in ../example (CocoaPods).
 */

type Result = { ok: boolean; title: string; body: string };

const isModuleLinked = TurboModuleRegistry.get('JudoKitReactNative') != null;

const newReference = () => `spm-${Date.now()}`;

export default function App() {
  const [token, setToken] = useState('');
  const [secret, setSecret] = useState('');
  const [paymentSession, setPaymentSession] = useState('');
  const [judoId, setJudoId] = useState('');
  const [amount, setAmount] = useState('0.15');
  const [currency, setCurrency] = useState('GBP');
  const [merchantId, setMerchantId] = useState('merchant.com.judopay.example');
  const [isSandboxed, setIsSandboxed] = useState(true);
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<Result | undefined>();

  const judo = useMemo(() => {
    const authorization: JudoAuthorization = paymentSession
      ? { token, paymentSession }
      : { token, secret };
    const instance = new JudoPay(authorization);
    instance.isSandboxed = isSandboxed;
    return instance;
  }, [token, secret, paymentSession, isSandboxed]);

  const configuration = (): JudoConfiguration => ({
    judoId,
    amount: { value: amount, currency },
    reference: {
      consumerReference: 'judokit-react-native-example-spm',
      paymentReference: newReference(),
    },
    applePayConfiguration: {
      merchantId,
      countryCode: 'GB',
      paymentSummaryItems: [{ label: 'JudoKit SPM example', amount }],
    },
  });

  const run = (title: string, action: () => Promise<unknown>) => {
    setBusy(true);
    setResult(undefined);
    action()
      .then((response) =>
        setResult({ ok: true, title, body: JSON.stringify(response, null, 2) })
      )
      .catch((error: Error) =>
        setResult({ ok: false, title, body: error?.message ?? String(error) })
      )
      .finally(() => setBusy(false));
  };

  const actions: Array<{ title: string; action: () => Promise<unknown> }> = [
    {
      title: 'Card payment',
      action: () =>
        judo.invokeTransaction(JudoTransactionType.Payment, configuration()),
    },
    {
      title: 'Card pre-auth',
      action: () =>
        judo.invokeTransaction(JudoTransactionType.PreAuth, configuration()),
    },
    {
      title: 'Payment methods screen',
      action: () =>
        judo.invokePaymentMethodScreen(
          JudoTransactionMode.Payment,
          configuration()
        ),
    },
    {
      title: 'Apple Pay available?',
      action: () => judo.isApplePayAvailableWithConfiguration(configuration()),
    },
    {
      title: 'Apple Pay payment',
      action: () =>
        judo.invokeApplePay(JudoTransactionMode.Payment, configuration()),
    },
  ];

  return (
    <View style={styles.screen}>
      <StatusBar barStyle="dark-content" />
      <ScrollView
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
      >
        <Text style={styles.title}>JudoKit · Swift Package Manager</Text>
        <Text
          testID="module-status"
          style={[
            styles.badge,
            isModuleLinked ? styles.okBox : styles.errorBox,
            isModuleLinked ? styles.okText : styles.errorText,
          ]}
        >
          {isModuleLinked
            ? 'Native module linked via SwiftPM'
            : 'Native module NOT linked — run `yarn example-spm spm`'}
        </Text>

        <Text style={styles.section}>Authorization</Text>
        <Field label="Token" value={token} onChangeText={setToken} />
        <Field
          label="Secret"
          value={secret}
          onChangeText={setSecret}
          secureTextEntry
        />
        <Field
          label="Payment session (instead of secret)"
          value={paymentSession}
          onChangeText={setPaymentSession}
        />
        <View style={styles.row}>
          <Text style={styles.label}>Sandbox</Text>
          <Switch value={isSandboxed} onValueChange={setIsSandboxed} />
        </View>

        <Text style={styles.section}>Transaction</Text>
        <Field label="Judo ID" value={judoId} onChangeText={setJudoId} />
        <View style={styles.row}>
          <View style={styles.flex}>
            <Field
              label="Amount"
              value={amount}
              onChangeText={setAmount}
              keyboardType="decimal-pad"
            />
          </View>
          <View style={styles.currency}>
            <Field
              label="Currency"
              value={currency}
              onChangeText={setCurrency}
            />
          </View>
        </View>
        <Field
          label="Apple Pay merchant ID"
          value={merchantId}
          onChangeText={setMerchantId}
        />

        <Text style={styles.section}>Try it</Text>
        {actions.map(({ title, action }) => (
          <Pressable
            key={title}
            disabled={busy}
            onPress={() => run(title, action)}
            style={({ pressed }) => [
              styles.button,
              (pressed || busy) && styles.buttonPressed,
            ]}
          >
            <Text style={styles.buttonText}>{title}</Text>
          </Pressable>
        ))}

        {result && (
          <View
            testID="result"
            style={[styles.result, result.ok ? styles.okBox : styles.errorBox]}
          >
            <Text style={styles.resultTitle}>
              {result.ok ? '✓' : '✗'} {result.title}
            </Text>
            <Text selectable style={styles.mono}>
              {result.body}
            </Text>
          </View>
        )}
      </ScrollView>
    </View>
  );
}

function Field(
  props: React.ComponentProps<typeof TextInput> & { label: string }
) {
  const { label, ...input } = props;
  return (
    <View style={styles.field}>
      <Text style={styles.label}>{label}</Text>
      <TextInput
        autoCapitalize="none"
        autoCorrect={false}
        style={styles.input}
        {...input}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: '#f6f6f8' },
  content: { padding: 16, paddingTop: 64, paddingBottom: 48 },
  title: { fontSize: 22, fontWeight: '700', marginBottom: 12 },
  badge: {
    borderRadius: 8,
    overflow: 'hidden',
    paddingHorizontal: 12,
    paddingVertical: 8,
    fontWeight: '600',
  },
  okBox: { backgroundColor: '#dff5e3' },
  errorBox: { backgroundColor: '#fde2e1' },
  okText: { color: '#14532d' },
  errorText: { color: '#7f1d1d' },
  section: {
    fontSize: 13,
    fontWeight: '600',
    color: '#6b6b76',
    textTransform: 'uppercase',
    marginTop: 24,
    marginBottom: 8,
  },
  field: { marginBottom: 10 },
  label: { fontSize: 13, color: '#3a3a44', marginBottom: 4 },
  input: {
    backgroundColor: '#fff',
    borderRadius: 8,
    borderWidth: StyleSheet.hairlineWidth,
    borderColor: '#c7c7cc',
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 15,
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 12,
  },
  flex: { flex: 1 },
  currency: { width: 110 },
  button: {
    backgroundColor: '#3e2bce',
    borderRadius: 10,
    paddingVertical: 14,
    alignItems: 'center',
    marginBottom: 10,
  },
  buttonPressed: { opacity: 0.6 },
  buttonText: { color: '#fff', fontSize: 16, fontWeight: '600' },
  result: { borderRadius: 10, padding: 12, marginTop: 8 },
  resultTitle: { fontWeight: '700', marginBottom: 6 },
  mono: { fontFamily: 'Menlo', fontSize: 12 },
});
