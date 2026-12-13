<script setup lang="ts">
import Layout from '../components/Layout.vue';
import { guard, loadFile } from '../data/loader';
import { gradeLevel } from '../levels';
import { SORT_HELP, type HelpBlock } from '../help';
import { percent, rule } from '../format';

interface Input {
  id: string; title: string; note: string | null; value: number; points: number; maxPoints: number; matched: number; bands: { rule: string; points: number }[];
}
interface Component { id: string; title: string; score: number; grade: string; maxPoints: number; inputs: Input[] }
interface Scoring {
  overall: { score: number; grade: string; formula: string };
  gradeBands: { rule: string; label: string }[];
  components: Component[];
}

const loaded = guard(() => loadFile('scoring') as unknown as Scoring);
const scoring = loaded.value;

// A share is measured in percent: 68.7%, and its bands read "< 10%". The title says so in words, so its "(%)" goes.
const isPercent = (input: Input) => input.id.endsWith('Percent');
const titleOf = (input: Input) => input.title.replace(/ \(%\)$/, '');
const measured = (input: Input) => (isPercent(input) ? percent(input.value) : String(input.value));
const ruleOf = (input: Input, text: string) => rule(isPercent(input) ? text.replace(/\d+(\.\d+)?/g, '$&%') : text);
// the bands in the order of the thresholds, the band of a value that is not defined last; `matched` counts in the order of the data
const bandsOf = (input: Input) => input.bands.map((band, index) => ({ band, index })).sort((a, b) => Number(a.band.rule === 'not defined') - Number(b.band.rule === 'not defined'));

const HELP: HelpBlock[] = [
  {
    heading: 'What the scores are',
    text: 'The four health scores (coupling, complexity, cohesion and design quality) each run from 0 to 100. The overall score is their average. Each score is the sum of the points of two or three JAR-wide values, listed in the table of the score.'
  },
  {
    heading: 'Reading a row',
    text: 'Read a row from left to right: the value measured in this JAR, the points it earns of the points it could earn, and below the row all bands of the value with the points of each. The band the measured value falls in is marked with a triangle and the value.'
  },
  {
    heading: 'Bands',
    text: 'The bands and their points are thresholds, not measurements. They are set in the thresholds file, and the Legend lists them.'
  },
  SORT_HELP
];
</script>

<template>
  <Layout page="scoring" title="Scoring" :error="loaded.error" :help="HELP">
    <template v-if="scoring">
      <section class="card overall">
        <div class="score-box">
          <div class="big">{{ scoring.overall.score }}</div>
          <span :class="['chip', 'lv-' + gradeLevel(scoring.overall.grade, scoring.gradeBands)]">{{ scoring.overall.grade }}</span>
        </div>
        <div class="parts">
          <div v-for="c in scoring.components" :key="c.id" class="part">
            <a :href="'#' + c.id">{{ c.title }}</a>
            <span class="track"><span :class="['fill', 'lvf-' + gradeLevel(c.grade, scoring.gradeBands)]" :style="{ width: c.score + '%' }" /></span>
            <span class="num">{{ c.score }}</span>
          </div>
          <div class="grades" aria-label="Grades">
            <span
              v-for="g in scoring.gradeBands"
              :key="g.label"
              :class="['chip', 'lv-' + gradeLevel(g.label, scoring.gradeBands), { current: g.label === scoring.overall.grade }]"
            >{{ g.label }} <span class="muted">{{ rule(g.rule) }}</span></span>
          </div>
        </div>
      </section>

      <section v-for="c in scoring.components" :id="c.id" :key="c.id" class="card component">
        <header>
          <h2>{{ c.title }}</h2>
          <div><span class="big small">{{ c.score }}</span><span class="muted"> / {{ c.maxPoints }}</span> <span :class="['chip', 'lv-' + gradeLevel(c.grade, scoring.gradeBands)]">{{ c.grade }}</span></div>
        </header>
        <table>
          <colgroup><col class="c-value" /><col class="c-measured" /><col class="c-points" /><col class="c-bands" /></colgroup>
          <thead><tr><th>Measure</th><th class="num">Value</th><th>Points</th><th>Bands (▼ marks the value)</th></tr></thead>
          <tbody>
            <tr v-for="i in c.inputs" :key="i.id">
              <td>
                {{ titleOf(i) }}
                <div v-if="i.note" class="muted small">{{ i.note }}</div>
              </td>
              <td class="num">{{ measured(i) }}</td>
              <td>
                <div class="points"><span class="track"><span :class="['fill', i.points === i.maxPoints ? 'lvf-ok' : i.points === 0 ? 'lvf-critical' : 'lvf-medium']" :style="{ width: (100 * i.points) / i.maxPoints + '%' }" /></span>
                <span class="num">{{ i.points }} / {{ i.maxPoints }}</span></div>
              </td>
              <td>
                <div class="bands">
                  <div v-for="{ band: b, index } in bandsOf(i)" :key="b.rule" :class="['band', { matched: index === i.matched }]">
                    <span class="marker">{{ index === i.matched ? '▼ ' + measured(i) : '' }}</span>
                    <span class="rule">{{ ruleOf(i, b.rule) }}</span>
                    <span class="pts"><b>{{ b.points }}</b> points</span>
                  </div>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </section>
    </template>
  </Layout>
</template>

<style scoped>
.card { margin-bottom: var(--space-4); min-width: 0; }
.overall { display: flex; flex-wrap: wrap; gap: var(--space-4); align-items: center; }
.score-box { display: flex; flex-direction: column; align-items: center; gap: var(--space-1); min-width: 120px; }
.big { font-size: var(--fs-5); font-weight: 600; line-height: 1.15; font-variant-numeric: tabular-nums; }
.big.small { font-size: var(--fs-4); }
.parts { flex: 1; min-width: 260px; display: grid; gap: var(--space-2); }
.part { display: grid; grid-template-columns: 130px 1fr 36px; align-items: center; gap: var(--space-2); }
.track { display: block; height: 8px; background: var(--data-track); border-radius: 2px; overflow: hidden; }
.fill { display: block; height: 100%; }
.grades { display: flex; flex-wrap: wrap; gap: var(--space-2); margin-top: var(--space-2); }
.chip.current { outline: 2px solid currentColor; }
header { display: flex; justify-content: space-between; align-items: baseline; flex-wrap: wrap; gap: var(--space-2); }
h2 { margin: 0 0 var(--space-2); }
table { border-collapse: collapse; width: 100%; table-layout: fixed; }
.c-value { width: 32%; }
.c-measured { width: 9%; }
.c-points { width: 15%; }
.c-bands { width: 44%; }
th, td { padding: var(--space-2); border-bottom: 1px solid var(--border); text-align: left; vertical-align: top; }
th { color: var(--text-muted); font-size: var(--fs-1); }
.num { text-align: right; font-variant-numeric: tabular-nums; }
.points { min-width: 140px; display: grid; gap: 2px; }
.bands { display: flex; flex-wrap: wrap; gap: var(--space-1); }
.band { display: grid; grid-template-rows: 1.4em auto auto; min-width: 84px; padding: 0 var(--space-2) var(--space-1); border: 1px solid var(--border); border-radius: var(--radius); color: var(--text-muted); text-align: center; }
.band .marker { font-size: var(--fs-1); font-weight: 600; color: var(--accent); }
.band .rule { white-space: nowrap; }
.band .pts { font-size: var(--fs-1); white-space: nowrap; }
.band.matched { border-color: var(--accent); color: var(--text); background: var(--accent-bg); }
</style>
