// The help of the dialogs follows the style guide: a block has at most three sentences.
import { describe, expect, it } from 'vitest';
import { CLASS_DSM_HELP, CLASS_SCATTER_HELP, CLASS_TREEMAP_HELP } from '../src/classHelp';
import { DSM_HELP } from '../src/dsmHelp';
import { GRAPH_HELP } from '../src/graphHelp';
import { hotspotsHelp } from '../src/hotspotsHelp';
import { SCATTER_HELP } from '../src/scatterHelp';
import { SORT_HELP } from '../src/help';
import { TREEMAP_HELP } from '../src/treemapHelp';

const sentences = (text: string): number => text.split(/(?<=[a-z0-9)])\.\s+(?=[A-Z])/).length;

const HOTSPOTS_HELP = hotspotsHelp(id => id, 10);

describe('help blocks', () => {
  const lists = { CLASS_DSM_HELP, CLASS_SCATTER_HELP, CLASS_TREEMAP_HELP, DSM_HELP, GRAPH_HELP, HOTSPOTS_HELP, SCATTER_HELP, TREEMAP_HELP, SORT_HELP: [SORT_HELP] };
  for (const [name, blocks] of Object.entries(lists)) {
    it(`${name}: every block has at most three sentences`, () => {
      for (const block of blocks) {
        expect(sentences(block.text), `${name}: ${block.heading}`).toBeLessThanOrEqual(3);
      }
    });
  }
});

describe('help block count', () => {
  const lists = { DSM_HELP, GRAPH_HELP, HOTSPOTS_HELP, SCATTER_HELP, TREEMAP_HELP };
  for (const [name, blocks] of Object.entries(lists)) {
    it(`${name}: three to six blocks, the shared sort block not counted`, () => {
      const own = blocks.filter(block => block !== SORT_HELP).length;
      expect(own).toBeGreaterThanOrEqual(3);
      expect(own).toBeLessThanOrEqual(6);
    });
  }
});
