import { answerParts } from './answer-parts';

describe('answerParts', () => {
  it('splits citation markers from text', () => {
    expect(answerParts('Restart it [1] or use [12].')).toEqual([
      { text: 'Restart it ', citation: null },
      { text: '[1]', citation: 1 },
      { text: ' or use ', citation: null },
      { text: '[12]', citation: 12 },
      { text: '.', citation: null }
    ]);
  });

  it('leaves brackets that are not numbers as text', () => {
    expect(answerParts('See [note] and [1a].')).toEqual([{ text: 'See [note] and [1a].', citation: null }]);
  });
});
