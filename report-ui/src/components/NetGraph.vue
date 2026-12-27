<script setup lang="ts">
// A small network without direction: circles and lines. The page decides what is drawn.
import cytoscape, { type Core } from 'cytoscape';
import fcose from 'cytoscape-fcose';
import { onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { css } from '../chart';
import Icon from './Icon.vue';

cytoscape.use(fcose);

export interface NetNode { id: string; label: string; size: number; tip: string; kind?: 'centre' | 'muted' }
export interface NetEdge { a: string; b: string; weight: number; tip: string }
const props = withDefaults(defineProps<{ nodes: NetNode[]; edges: NetEdge[]; height?: string; label: string }>(), { height: '480px' });
const emit = defineEmits<{ pick: [id: string] }>();
const box = ref<HTMLElement>();
const tip = ref('');
let cy: Core | undefined;

function draw() {
  if (!cy) return;
  const top = Math.max(1, ...props.nodes.map((n) => n.size));
  const heavy = Math.max(1, ...props.edges.map((e) => e.weight));
  cy.elements().remove();
  cy.add([
    ...props.nodes.map((n) => ({ data: { id: n.id, label: n.label, d: 14 + 34 * Math.sqrt(n.size / top), tip: n.tip }, classes: n.kind ?? '' })),
    ...props.edges.map((e, i) => ({ data: { id: `e${i}`, source: e.a, target: e.b, w: 1 + 7 * (e.weight / heavy), tip: e.tip } }))
  ]);
  tip.value = '';
  cy.layout({ name: 'fcose', animate: false, randomize: true, quality: 'proof', nodeSeparation: 120, idealEdgeLength: 150, nodeRepulsion: 12000, padding: 30 } as unknown as cytoscape.LayoutOptions).run();
  if (cy.zoom() > 1.3) { cy.zoom(1.3); cy.center(); }
}

onMounted(() => {
  cy = cytoscape({
    container: box.value!, minZoom: 0.2, maxZoom: 3, userZoomingEnabled: false,
    style: [
      { selector: 'node', style: { width: 'data(d)', height: 'data(d)', 'background-color': css('--level-low'), 'border-width': 2, 'border-color': css('--surface'), label: 'data(label)', 'font-size': 16, color: css('--text'), 'text-valign': 'bottom', 'text-margin-y': 4, 'text-background-color': css('--surface'), 'text-background-opacity': 0.85, 'text-background-padding': '2px' } },
      { selector: 'node.centre', style: { 'background-color': css('--level-high') } },
      { selector: 'node.muted', style: { 'background-color': css('--none') } },
      { selector: 'edge', style: { width: 'data(w)', 'line-color': '#7a828f', opacity: 0.4, 'curve-style': 'bezier' } },
      { selector: '.dim', style: { opacity: 0.1 } },
      { selector: 'edge.near', style: { opacity: 0.9, 'line-color': css('--level-low') } }
    ] as unknown as cytoscape.StylesheetJson
  });
  cy.on('mouseover', 'node, edge', (e) => {
    const near = e.target.isNode() ? e.target.closedNeighborhood() : e.target.union(e.target.connectedNodes());
    cy!.elements().not(near).addClass('dim');
    near.edges().addClass('near');
    tip.value = e.target.data('tip');
  });
  cy.on('mouseout', 'node, edge', () => { cy!.elements().removeClass('dim near'); tip.value = ''; });
  cy.on('tap', 'node', (e) => emit('pick', e.target.id()));
  draw();
});
onBeforeUnmount(() => cy?.destroy());
watch(() => [props.nodes, props.edges], draw);
const zoom = (f: number) => cy?.zoom({ level: cy.zoom() * f, renderedPosition: { x: cy.width() / 2, y: cy.height() / 2 } });
</script>

<template>
  <div class="net">
    <div ref="box" :style="{ height }" role="img" :aria-label="label" />
    <div class="tools">
      <button type="button" class="btn-icon" title="Zoom in" aria-label="Zoom in" @click="zoom(1.25)">+</button>
      <button type="button" class="btn-icon" title="Zoom out" aria-label="Zoom out" @click="zoom(0.8)">−</button>
      <button type="button" class="btn-icon" title="Fit the picture" aria-label="Fit the picture" @click="cy?.fit(undefined, 30)"><Icon name="fit" /></button>
    </div>
    <p class="tip">{{ tip || ' ' }}</p>
  </div>
</template>

<style scoped>
.net { position: relative; }
.tools { position: absolute; top: 0; right: 0; display: grid; gap: var(--space-1); }
.tip { margin: var(--space-1) 0 0; min-height: 1.5em; }
</style>
