<script setup lang="ts">
import * as echarts from 'echarts/core';
import { BarChart, HeatmapChart, ScatterChart, TreemapChart } from 'echarts/charts';
import { GraphicComponent, GridComponent, LegendComponent, MarkAreaComponent, MarkLineComponent, TooltipComponent, VisualMapComponent } from 'echarts/components';
import { LabelLayout } from 'echarts/features';
import { CanvasRenderer, SVGRenderer } from 'echarts/renderers';
import { onBeforeUnmount, onMounted, ref, watch } from 'vue';

echarts.use([BarChart, HeatmapChart, ScatterChart, TreemapChart, GraphicComponent, GridComponent, LegendComponent, MarkAreaComponent, MarkLineComponent, TooltipComponent, VisualMapComponent, LabelLayout, CanvasRenderer, SVGRenderer]);

const props = defineProps<{ option: echarts.EChartsCoreOption; height?: string; label?: string }>();
const emit = defineEmits<{ pick: [name: string]; point: [data: unknown]; column: [index: number] }>();
const el = ref<HTMLElement>();
let chart: echarts.ECharts | undefined;
let observer: ResizeObserver | undefined;

onMounted(() => {
  chart = echarts.init(el.value!);
  chart.setOption(props.option);
  chart.on('click', (event) => emit('point', event.data));
  chart.on('click', (event) => emit('pick', String((event.data as { name?: string } | undefined)?.name ?? event.name)));
  // a bar is narrow: a click anywhere above its place on the axis counts, also in the gap and over a short bar
  chart.getZr().on('click', (event) => {
    const at = [event.offsetX, event.offsetY];
    if (chart?.containPixel('grid', at)) emit('column', Math.round(chart.convertFromPixel({ seriesIndex: 0 }, at)[0]));
  });
  observer = new ResizeObserver(() => chart?.resize());
  observer.observe(el.value!);
});
/** The chart as a PNG data URL, on the background of the page. */
function png(background: string): string | undefined {
  return chart?.getDataURL({ type: 'png', pixelRatio: 2, backgroundColor: background });
}
/** The chart as an SVG data URL, drawn again by a detached chart with the SVG renderer, on the background of the page. */
function svg(background: string): string | undefined {
  if (!chart || !el.value) return undefined;
  const copy = echarts.init(null, null, { renderer: 'svg', ssr: true, width: el.value.clientWidth, height: el.value.clientHeight });
  copy.setOption({ ...(props.option as object), backgroundColor: background, animation: false });
  const text = copy.renderToSVGString();
  copy.dispose();
  return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(text)}`;
}
defineExpose({ png, svg });
// An update is not drawn in again: a click that marks a point must not replay the lines of the chart.
watch(() => props.option, (option) => chart?.setOption({ ...(option as object), animation: false }, true));
onBeforeUnmount(() => {
  observer?.disconnect();
  chart?.dispose();
});
</script>

<template>
  <div ref="el" class="chart" role="img" :aria-label="label" :style="{ height: height ?? '360px' }" />
</template>

<style scoped>
.chart { width: 100%; }
</style>
