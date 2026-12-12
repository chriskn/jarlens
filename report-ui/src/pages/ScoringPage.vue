<script setup lang="ts">
import Layout from '../components/Layout.vue';
import { guard, loadFile } from '../data/loader';
import { link } from '../links';
import { gradeLevel, nextBand } from '../summary';

interface Input {
  id: string; title: string; value: number; points: number; maxPoints: number; matched: number; bands: { rule: string; points: number }[];
}
interface Component { id: string; title: string; score: number; grade: string; maxPoints: number; inputs: Input[] }
interface Scoring {
  overall: { score: number; grade: string; formula: string };
  gradeBands: { rule: string; label: string }[];
  components: Component[];
}

const loaded = guard(() => loadFile('scoring') as unknown as Scoring);
const scoring = loaded.value;
</script>

<template>
  <Layout page="scoring" title="Scoring" :error="loaded.error">
    <template v-if="scoring">
      <p class="muted lead">
        Four health scores from 0 to 100 describe the JAR. Each is the sum of the points of a few JAR-wide values, and the overall score is {{ scoring.overall.formula }}.
        The points per band are thresholds (<code>healthPoints</code>), not measurements: change them with <code>--thresholds</code>, see <a :href="link('legend')">the Legend</a>.
      </p>

      <section class="card overall">
        <div class="score-box">
          <div class="big">{{ scoring.overall.score }}</div>
          <span :class="['chip', 'grade-' + gradeLevel(scoring.overall.grade)]">{{ scoring.overall.grade }}</span>
        </div>
        <div class="parts">
          <div v-for="c in scoring.components" :key="c.id" class="part">
            <a :href="'#' + c.id">{{ c.title }}</a>
            <span class="track"><span :class="['fill', 'lvl-' + gradeLevel(c.grade)]" :style="{ width: c.score + '%' }" /></span>
            <span class="num">{{ c.score }}</span>
          </div>
          <div class="grades" aria-label="Grades">
            <span
              v-for="g in scoring.gradeBands"
              :key="g.label"
              :class="['chip', 'grade-' + gradeLevel(g.label), { current: g.label === scoring.overall.grade }]"
            >{{ g.label }} <span class="muted">{{ g.rule }}</span></span>
          </div>
        </div>
      </section>

      <section v-for="c in scoring.components" :id="c.id" :key="c.id" class="card component">
        <header>
          <h2>{{ c.title }}</h2>
          <div><span class="big small">{{ c.score }}</span><span class="muted"> / {{ c.maxPoints }}</span> <span :class="['chip', 'grade-' + gradeLevel(c.grade)]">{{ c.grade }}</span></div>
        </header>
        <table>
          <thead><tr><th>Value</th><th class="num">Measured</th><th>Points</th><th>Bands</th><th>To gain points</th></tr></thead>
          <tbody>
            <tr v-for="i in c.inputs" :key="i.id">
              <td>{{ i.title }}<br /><code class="muted">{{ i.id }}</code></td>
              <td class="num">{{ i.value }}</td>
              <td>
                <div class="points"><span class="track"><span :class="['fill', i.points === i.maxPoints ? 'lvl-ok' : i.points === 0 ? 'lvl-critical' : 'lvl-medium']" :style="{ width: (100 * i.points) / i.maxPoints + '%' }" /></span>
                <span class="num">{{ i.points }} / {{ i.maxPoints }}</span></div>
              </td>
              <td>
                <div class="bands">
                  <span v-for="(b, index) in i.bands" :key="b.rule" :class="['band', { matched: index === i.matched }]" :title="index === i.matched ? 'the band of the measured value' : ''">
                    {{ b.rule }} <b>{{ b.points }}</b>
                  </span>
                </div>
              </td>
              <td>
                <template v-if="nextBand(i)">{{ nextBand(i)!.rule }} would give <b>+{{ nextBand(i)!.gain }}</b></template>
                <span v-else class="muted">best band</span>
              </td>
            </tr>
          </tbody>
        </table>
      </section>
    </template>
  </Layout>
</template>

<style scoped>
.lead { max-width: 80ch; }
.card { margin-bottom: var(--space-4); min-width: 0; }
.overall { display: flex; flex-wrap: wrap; gap: var(--space-4); align-items: center; }
.score-box { display: flex; flex-direction: column; align-items: center; gap: var(--space-1); min-width: 120px; }
.big { font-size: var(--fs-5); font-weight: 600; line-height: 1.15; font-variant-numeric: tabular-nums; }
.big.small { font-size: var(--fs-4); }
.parts { flex: 1; min-width: 260px; display: grid; gap: var(--space-2); }
.part { display: grid; grid-template-columns: 130px 1fr 36px; align-items: center; gap: var(--space-2); }
.track { display: block; height: 8px; background: var(--data-track); border-radius: 2px; overflow: hidden; }
.fill { display: block; height: 100%; }
.lvl-ok { background: var(--level-ok); }
.lvl-low { background: var(--level-low); }
.lvl-medium { background: var(--level-medium); }
.lvl-critical { background: var(--level-critical); }
.grades { display: flex; flex-wrap: wrap; gap: var(--space-2); margin-top: var(--space-2); }
.chip.current { outline: 2px solid currentColor; }
.grade-ok { background: var(--level-ok-bg); color: var(--level-ok); }
.grade-low { background: var(--level-low-bg); color: var(--level-low); }
.grade-medium { background: var(--level-medium-bg); color: var(--level-medium); }
.grade-critical { background: var(--level-critical-bg); color: var(--level-critical); }
header { display: flex; justify-content: space-between; align-items: baseline; flex-wrap: wrap; gap: var(--space-2); }
h2 { margin: 0 0 var(--space-2); }
table { border-collapse: collapse; width: 100%; }
th, td { padding: var(--space-2); border-bottom: 1px solid var(--border); text-align: left; vertical-align: top; }
th { color: var(--text-muted); font-size: var(--fs-1); }
.num { text-align: right; font-variant-numeric: tabular-nums; }
.points { min-width: 140px; display: grid; gap: 2px; }
.bands { display: flex; flex-wrap: wrap; gap: var(--space-1); min-width: 260px; }
.band { border: 1px solid var(--border); border-radius: var(--radius); padding: 0 var(--space-2); font-size: var(--fs-1); white-space: nowrap; color: var(--text-muted); }
.band.matched { border-color: var(--accent); color: var(--text); background: var(--accent-bg); }
</style>
