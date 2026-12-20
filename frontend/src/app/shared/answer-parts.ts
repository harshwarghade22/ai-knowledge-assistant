/** A piece of an answer: plain text, or a [n] citation marker (text "[n]", citation n). */
export interface AnswerPart {
  text: string;
  citation: number | null;
}

/** Splits "Restart it [1] or [2]." into text and citation parts, so [n] can render as a link without innerHTML. */
export function answerParts(answer: string): AnswerPart[] {
  return answer
    .split(/(\[\d+\])/)
    .filter(piece => piece !== '')
    .map(piece => {
      const match = /^\[(\d+)\]$/.exec(piece);
      return { text: piece, citation: match ? Number(match[1]) : null };
    });
}
