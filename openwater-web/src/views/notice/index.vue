<template>
  <div class="notice-container">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>通知公告</span>
          <!-- T5：写端按钮挂 v-perms（R-W4；码=V13 BUTTON 5042「公告发布」ops:notice:save 种子逐字） -->
          <el-button v-perms="'ops:notice:save'" type="primary" :icon="Plus" @click="openAdd">新增公告</el-button>
        </div>
      </template>

      <!-- T5（B2-7）：数据源 GET /api/ops/notice/latest（NoticeController 实码：limit clamp 1..20、
           createTime 倒序、deleted=0）；本页 limit=20 取满。列表只读（端点无分页/筛选参）。 -->
      <el-table :data="list" stripe v-loading="loading" border>
        <el-table-column type="index" label="#" width="50" />
        <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
        <el-table-column prop="content" label="内容" min-width="300" show-overflow-tooltip>
          <template #default="{ row }">{{ row.content || '-' }}</template>
        </el-table-column>
        <el-table-column prop="publisher" label="发布人" width="130">
          <template #default="{ row }">{{ row.publisher || '-' }}</template>
        </el-table-column>
        <el-table-column label="发布时间" width="180">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right" align="center">
          <template #default="{ row }">
            <!-- T5：删除挂 v-perms（V13 5043「公告删除」ops:notice:delete 逐字）；confirm try/catch（用户取消静默） -->
            <el-button v-perms="'ops:notice:delete'" link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 新增公告：title 必填对齐后端 B1-4 守卫（空白 400「公告标题不能为空」，whitespace 规则同口径）；
         长度对齐 t_notice DDL（title VARCHAR(128) / content VARCHAR(1000)）。 -->
    <el-dialog v-model="dialogVisible" title="新增公告" width="560px">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="70px">
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" maxlength="128" show-word-limit placeholder="公告标题" />
        </el-form-item>
        <el-form-item label="内容" prop="content">
          <el-input v-model="form.content" type="textarea" :rows="6" maxlength="1000" show-word-limit placeholder="公告内容（可空）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">发布</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
// T5（B2-7 lead 扩展）：通知公告页落地（V13 5040「通知公告」path /ops/notice）。实码取证 NoticeController
// （module-ops）：GET /api/ops/notice/latest（@RequestParam limit，clamp 1..20）→ List<Notice>（非 PageResult）；
// POST /api/ops/notice/save（body Notice；title 空白后端 400「公告标题不能为空」→ 前端必填校验对齐）；
// POST /api/ops/notice/delete/{id}（POST 非 DELETE——api/notice.ts A10 备案一致）。
// publisher 后端自 CurrentUser 取（save 实码 setId(null)+deleted(0)+publisher），前端不回传。
// noticeType 固定 0 公告（表单无类型选择项；t_notice.notice_type DEFAULT 0 同口径）。
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { latestNotices, saveNotice, deleteNotice, type Notice } from '@/api/notice'
import { fmtTime } from '@/utils/format'

const list = ref<Notice[]>([])
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref()
const formRules = {
  title: [{ required: true, whitespace: true, message: '公告标题不能为空', trigger: 'blur' }]
}
const form = reactive({ title: '', content: '' })

async function loadData() {
  loading.value = true
  try {
    const res = await latestNotices(20) // 后端 clamp 上限 20，取满一屏
    if (res.code === 200) {
      list.value = res.data || []
    }
  } finally {
    loading.value = false
  }
}

function openAdd() {
  Object.assign(form, { title: '', content: '' })
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    saving.value = true
    try {
      const res = await saveNotice({ title: form.title.trim(), content: form.content, noticeType: 0 })
      if (res.code === 200) {
        ElMessage.success('公告发布成功')
        dialogVisible.value = false
        loadData()
      }
    } finally {
      saving.value = false
    }
  })
}

async function handleDelete(row: Notice) {
  try {
    await ElMessageBox.confirm(`确定删除公告「${row.title}」吗？`, '提示', { type: 'warning' })
  } catch { return /* 用户取消 */ }
  try {
    const res = await deleteNotice(row.id!)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      loadData()
    }
  } catch { /* 失败由拦截器统一提示 */ }
}

onMounted(() => {
  loadData()
})
</script>

<style scoped>
.notice-container { padding: 16px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
</style>
