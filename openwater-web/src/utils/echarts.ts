/**
 * ECharts 按需加载封装。
 *
 * 全量 `import * as echarts from 'echarts'` 会把所有图表/组件/渲染器打进包（约 1MB+）。
 * 本项目实际只用到 Line/Bar/Pie/Gauge 四种图 + 基础组件 + inside dataZoom，
 * 统一从这里注册并导出，视图请改为：
 *
 *   import * as echarts from '@/utils/echarts'
 *
 * 新增图表类型时，只需在本文件的 use() 列表中注册对应模块。
 */
import * as echarts from 'echarts/core'
import { BarChart, GaugeChart, LineChart, PieChart } from 'echarts/charts'
import {
  DataZoomComponent,
  DataZoomInsideComponent,
  GridComponent,
  LegendComponent,
  TitleComponent,
  TooltipComponent
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

echarts.use([
  // 图表
  LineChart,
  BarChart,
  PieChart,
  GaugeChart,
  // 组件
  TitleComponent,
  TooltipComponent,
  GridComponent,
  LegendComponent,
  DataZoomComponent,
  DataZoomInsideComponent,
  // 渲染器
  CanvasRenderer
])

export * from 'echarts/core'
export default echarts
