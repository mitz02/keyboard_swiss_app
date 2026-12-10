import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import path from 'node:path';
import { describe, it } from 'node:test';

const require = createRequire(import.meta.url);
const distDir =
  process.env.PREDICTION_DIST_DIR ||
  path.resolve(process.cwd(), 'prediction-dist');
const { PredictionEngine } = require(path.join(distDir, 'predictionEngine.js'));

const SAMPLE_PRODUCTS = [
  {
    id: 'p1',
    name: 'Ankara Luxury Boubou',
    price: 25000,
    formattedPrice: '₦25,000',
    category: 'Fabrics',
    stock: 8,
    availability: 'In Stock',
    description: 'Handcrafted Ankara boubou gown',
  },
  {
    id: 'p2',
    name: 'Oraimo FreePods Pro',
    price: 38500,
    formattedPrice: '₦38,500',
    category: 'Electronics',
    stock: 4,
    availability: 'Low Stock',
    description: 'Wireless ANC earbuds',
  },
];

describe('PredictionEngine', () => {
  it('completes current-word prefixes accurately (Deliv, Avail)', () => {
    const engine = new PredictionEngine();

    const deliv = engine.predict('Deliv');
    const delivTexts = deliv.suggestions.map((s) => s.text.toLowerCase());
    assert.ok(
      delivTexts.includes('delivery'),
      `Expected delivery in ${delivTexts.join(', ')}`,
    );
    assert.ok(
      delivTexts.some((t) => t.startsWith('deliver')),
      `Expected deliver* in ${delivTexts.join(', ')}`,
    );

    const avail = engine.predict('Avail');
    const availTexts = avail.suggestions.map((s) => s.text.toLowerCase());
    assert.ok(
      availTexts.includes('available'),
      `Expected available in ${availTexts.join(', ')}`,
    );
  });

  it('predicts next words using bigram and trigram context', () => {
    const engine = new PredictionEngine();

    const thankYouFor = engine.predict('Thank you for ');
    const thankTexts = thankYouFor.suggestions.map((s) => s.text.toLowerCase());
    assert.ok(
      thankTexts.includes('your') ||
        thankTexts.includes('patronage') ||
        thankTexts.includes('shopping'),
      `Expected contextual next word for "Thank you for ", got ${thankTexts.join(', ')}`,
    );

    const yourOrder = engine.predict('Your order ');
    const orderTexts = yourOrder.suggestions.map((s) => s.text.toLowerCase());
    assert.ok(
      orderTexts.includes('is') ||
        orderTexts.includes('has') ||
        orderTexts.includes('will'),
      `Expected is/has/will for "Your order ", got ${orderTexts.join(', ')}`,
    );

    const paymentHas = engine.predict('Payment has ');
    const paymentTexts = paymentHas.suggestions.map((s) => s.text.toLowerCase());
    assert.ok(
      paymentTexts.includes('been'),
      `Expected "been" for "Payment has ", got ${paymentTexts.join(', ')}`,
    );
  });

  it('provides optional sentence completion without forcing it', () => {
    const engine = new PredictionEngine();
    const res = engine.predict('Your order is ', {
      sentenceCompletionEnabled: true,
    });
    assert.ok(
      res.sentenceCompletion && res.sentenceCompletion.length > 0,
      'Expected non-empty sentence completion for "Your order is "',
    );

    const disabled = engine.predict('Your order is ', {
      sentenceCompletionEnabled: false,
    });
    assert.equal(disabled.sentenceCompletion, null);
  });

  it('learns personal vocabulary, n-grams, and persists across snapshot reload', () => {
    const engine = new PredictionEngine();
    for (let i = 0; i < 4; i++) {
      engine.learnConfirmedWord('Chukwuemeka', ['Hello'], 'Hello Chukwuemeka');
      engine.learnConfirmedWord('confirmed', ['Opay'], 'Opay confirmed');
    }

    const prefixRes = engine.predict('Chukwu');
    assert.ok(
      prefixRes.suggestions.some((s) => s.text === 'Chukwuemeka'),
      'Expected learned customer name Chukwuemeka',
    );

    const snapshot = engine.exportSnapshot();
    const reloaded = new PredictionEngine();
    reloaded.loadSnapshot(snapshot);
    const reloadedRes = reloaded.predict('Opay ');
    assert.ok(
      reloadedRes.suggestions.some((s) => s.text.toLowerCase() === 'confirmed'),
      'Expected persisted bigram Opay -> confirmed after reload',
    );
  });

  it('applies soft negative learning without permanently blacklisting', () => {
    const engine = new PredictionEngine();
    engine.learnConfirmedWord('dispatched', ['order'], 'order dispatched');
    engine.learnConfirmedWord('ready', ['order'], 'order ready');

    for (let i = 0; i < 4; i++) {
      engine.recordRejectedSuggestion('dispatched', 'order');
    }
    const res = engine.predict('order d');
    assert.ok(
      res.suggestions.some((s) => s.text.toLowerCase().startsWith('d')),
      'Word should not be permanently blacklisted',
    );
  });

  it('corrects common typos and supports Undo protection', () => {
    const engine = new PredictionEngine();

    const cases = [
      ['Availble', 'Available'],
      ['Recieve', 'Receive'],
      ['Tommorow', 'Tomorrow'],
      ['Delivry', 'Delivery'],
    ];

    for (const [typo, expected] of cases) {
      const res = engine.predict(typo, { autocorrectEnabled: true });
      assert.ok(
        res.autocorrectCandidate,
        `Expected autocorrect candidate for ${typo}`,
      );
      assert.equal(res.autocorrectCandidate?.text, expected);
    }

    engine.recordCorrectionUndo('Availble', 'Available');
    const afterUndo = engine.predict('Availble', { autocorrectEnabled: true });
    assert.ok(
      afterUndo.autocorrectCandidate === null ||
        afterUndo.autocorrectCandidate.text !== 'Available',
      'Undone word should be protected from immediate re-correction',
    );
  });

  it('protects Nigerian Pidgin and saved catalogue product names from aggressive autocorrect', () => {
    const engine = new PredictionEngine();
    engine.setProducts(SAMPLE_PRODUCTS);

    const pidgin = engine.predict('abeg ', { locales: ['en-NG', 'pcm'] });
    assert.equal(pidgin.autocorrectCandidate, null);

    const wahala = engine.predict('wahala', { autocorrectEnabled: true });
    assert.equal(wahala.autocorrectCandidate, null);

    const prod = engine.predict('Oraimo');
    assert.ok(
      prod.suggestions.some((s) => s.text.toLowerCase().includes('oraimo')),
      'Expected catalogue product Oraimo in suggestions',
    );
  });

  it('infers context safely without assuming every message is business', () => {
    const engine = new PredictionEngine();
    assert.equal(engine.inferContext('How are you doing today'), 'general');
    assert.equal(
      engine.inferContext('Please send OPay transfer receipt'),
      'payment',
    );
    assert.equal(
      engine.inferContext('Dispatch rider is on the way to Lekki'),
      'delivery',
    );
  });

  it('disables predictions, autocorrect, and learning in sensitive/password fields', () => {
    const engine = new PredictionEngine();
    engine.learnConfirmedWord('SecretPass123', [], 'SecretPass123', true);

    const secretCheck = engine.predict('SecretPass');
    assert.ok(!secretCheck.suggestions.some((s) => s.text === 'SecretPass123'));

    const sensitive = engine.predict('Availble', { isSensitiveField: true });
    assert.equal(sensitive.suggestions.length, 0);
    assert.equal(sensitive.autocorrectCandidate, null);
    assert.equal(sensitive.sentenceCompletion, null);
  });

  it('computes predictions offline with low latency', () => {
    const engine = new PredictionEngine();
    engine.setProducts(SAMPLE_PRODUCTS);
    const start = performance.now();
    for (let i = 0; i < 100; i++) {
      engine.predict('Thank you for your pat');
    }
    const avgMs = (performance.now() - start) / 100;
    assert.ok(
      avgMs < 25,
      `Expected avg prediction latency < 25ms, got ${avgMs.toFixed(2)}ms`,
    );
  });
});
