<template>
  <div class="members-page">
    <div class="page-header">
      <div class="search-bar">
        <el-input
          v-model="searchKeyword"
          placeholder="搜索手机号/姓名..."
          clearable
          @keyup.enter="handleSearch"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
        <el-button type="primary" @click="handleSearch">
          <el-icon><Search /></el-icon>
          搜索
        </el-button>
        <el-button @click="handleReset">
          <el-icon><Refresh /></el-icon>
          重置
        </el-button>
        <el-button type="success" @click="openAddDialog">
          <el-icon><Plus /></el-icon>
          新增会员
        </el-button>
        <el-button v-if="isSuperAdmin && selectedIds.length > 0" type="danger" plain @click="handleBatchDelete">
          批量删除 ({{ selectedIds.length }})
        </el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="memberList" stripe @selection-change="handleSelectionChange">
      <el-table-column v-if="isSuperAdmin" type="selection" width="42" />
      <el-table-column prop="phone" label="手机号" width="140">
        <template #default="{ row }">
          <span class="member-phone" @click="viewDetail(row)">{{ row.phone }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="name" label="姓名" width="120" />
      <el-table-column prop="points" label="积分" width="90" align="center">
        <template #default="{ row }">
          <span class="member-points">{{ row.points ?? 0 }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="totalConsumption" label="累计消费" width="120" align="right">
        <template #default="{ row }">¥{{ Number(row.totalConsumption ?? 0).toFixed(2) }}</template>
      </el-table-column>
      <el-table-column prop="visitCount" label="消费次数" width="90" align="center">
        <template #default="{ row }">{{ row.visitCount ?? 0 }}</template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '已确认' : '未确认' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="address" label="地址" min-width="160" show-overflow-tooltip />
      <el-table-column prop="remark" label="备注" width="140" show-overflow-tooltip />
      <el-table-column prop="createOn" label="注册时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createOn) }}</template>
      </el-table-column>
      <el-table-column label="操作" :width="isSuperAdmin ? 190 : 140" fixed="right">
        <template #default="{ row }">
          <el-button type="primary" link size="small" @click="viewDetail(row)">详情</el-button>
          <el-button type="primary" link size="small" @click="openEditDialog(row)">编辑</el-button>
          <el-button v-if="isSuperAdmin" type="danger" link size="small" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination" v-if="total > 0">
      <el-pagination
        v-model:current-page="pageNum"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="loadMembers"
        @current-change="loadMembers"
      />
    </div>

    <el-dialog v-model="showAddDialog" :title="isEdit ? '编辑会员' : '新增会员'" width="520px">
      <el-form ref="memberFormRef" :model="memberForm" :rules="memberRules" label-width="80px">
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="memberForm.phone" placeholder="请输入 11 位手机号" maxlength="11" />
        </el-form-item>
        <el-form-item label="姓名" prop="name">
          <el-input v-model="memberForm.name" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="确认状态">
          <el-select v-model="memberForm.status" style="width: 100%">
            <el-option label="未确认" :value="0" />
            <el-option label="已确认" :value="1" />
          </el-select>
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="8">
            <el-form-item label="省份">
              <el-input v-model="memberForm.province" placeholder="省份" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="城市">
              <el-input v-model="memberForm.city" placeholder="城市" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="区">
              <el-input v-model="memberForm.county" placeholder="区/县" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="地址">
          <el-input v-model="memberForm.address" placeholder="详细地址" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="memberForm.remark" type="textarea" placeholder="备注信息" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showAddDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSaveMember">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="showDetailDialog" title="会员详情" width="500px">
      <div class="member-detail" v-if="currentMember">
        <div class="detail-header">
          <el-avatar :size="64">{{ currentMember.name?.charAt(0) || '会' }}</el-avatar>
          <div class="detail-info">
            <h3>{{ currentMember.name }}</h3>
            <p class="phone">{{ currentMember.phone }}</p>
            <el-tag :type="currentMember.status === 1 ? 'success' : 'info'">{{ currentMember.status === 1 ? '已确认' : '未确认' }}</el-tag>
          </div>
        </div>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="手机号">{{ currentMember.phone }}</el-descriptions-item>
          <el-descriptions-item label="姓名">{{ currentMember.name }}</el-descriptions-item>
          <el-descriptions-item label="省份">{{ currentMember.province || '-' }}</el-descriptions-item>
          <el-descriptions-item label="城市">{{ currentMember.city || '-' }}</el-descriptions-item>
          <el-descriptions-item label="区">{{ currentMember.county || '-' }}</el-descriptions-item>
          <el-descriptions-item label="地址" :span="2">{{ currentMember.address || '-' }}</el-descriptions-item>
          <el-descriptions-item label="当前积分">{{ currentMember.points ?? 0 }}</el-descriptions-item>
          <el-descriptions-item label="累计消费">¥{{ Number(currentMember.totalConsumption ?? 0).toFixed(2) }}</el-descriptions-item>
          <el-descriptions-item label="消费次数">{{ currentMember.visitCount ?? 0 }}</el-descriptions-item>
          <el-descriptions-item label="储值余额">¥{{ Number(currentMember.storedBalance ?? 0).toFixed(2) }}</el-descriptions-item>
          <el-descriptions-item label="最后消费时间">{{ formatDateTime(currentMember.lastVisitTime) }}</el-descriptions-item>
          <el-descriptions-item label="备注" :span="2">{{ currentMember.remark || '-' }}</el-descriptions-item>
          <el-descriptions-item label="注册时间">{{ formatDateTime(currentMember.createOn) }}</el-descriptions-item>
          <el-descriptions-item label="更新时间">{{ formatDateTime(currentMember.updateOn) }}</el-descriptions-item>
        </el-descriptions>
      </div>
      <template #footer>
        <el-button @click="showDetailDialog = false">关闭</el-button>
        <el-button type="primary" @click="openEditDialog(currentMember)">编辑</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Search, Refresh, Plus } from '@element-plus/icons-vue'
import { getMember, getMemberList, addMember as addMemberApi, updateMember, deleteMember } from '@/api/pos/pos'
import auth from '@/utils/permission'

/** 仅超级管理员（角色 admin）可删除会员 */
const isSuperAdmin = computed(() => auth.hasRole('admin'))
const selectedIds = ref<(number | string)[]>([])

function handleSelectionChange(rows: any[]) {
  selectedIds.value = rows.map(r => r.id)
}

const loading = ref(false)
const saving = ref(false)
const memberList = ref<any[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(20)
const searchKeyword = ref('')

const showAddDialog = ref(false)
const showDetailDialog = ref(false)
const isEdit = ref(false)
const currentMember = ref<any>(null)
const memberFormRef = ref<FormInstance>()

const emptyForm = () => ({
  id: undefined as number | undefined,
  phone: '',
  name: '',
  status: 0,
  province: '',
  city: '',
  county: '',
  address: '',
  remark: '',
})
const memberForm = ref(emptyForm())

const memberRules: FormRules = {
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的 11 位手机号', trigger: 'blur' },
  ],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
}

function formatDateTime(t?: string | number[]) {
  if (!t) return '-'
  if (Array.isArray(t)) {
    const [y, m, d, h = 0, min = 0, s = 0] = t
    return `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')} ${String(h).padStart(2, '0')}:${String(min).padStart(2, '0')}:${String(s).padStart(2, '0')}`
  }
  return String(t).replace('T', ' ').slice(0, 19)
}

onMounted(() => {
  loadMembers()
})

async function loadMembers() {
  loading.value = true
  try {
    const params: Record<string, any> = {
      pageNum: pageNum.value,
      pageSize: pageSize.value,
    }
    if (searchKeyword.value) {
      params.keyword = searchKeyword.value
    }
    const res: any = await getMemberList(params)
    memberList.value = res.rows || res.data || []
    total.value = res.total || 0
  } catch (e) {
    console.error(e)
    ElMessage.error('加载会员列表失败')
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pageNum.value = 1
  loadMembers()
}

function handleReset() {
  searchKeyword.value = ''
  pageNum.value = 1
  loadMembers()
}

function openAddDialog() {
  isEdit.value = false
  memberForm.value = emptyForm()
  showAddDialog.value = true
  memberFormRef.value?.clearValidate()
}

function openEditDialog(row: any) {
  if (!row) return
  isEdit.value = true
  showDetailDialog.value = false
  memberForm.value = {
    id: row.id,
    phone: row.phone || '',
    name: row.name || '',
    status: row.status ?? 0,
    province: row.province || '',
    city: row.city || '',
    county: row.county || '',
    address: row.address || '',
    remark: row.remark || '',
  }
  showAddDialog.value = true
  memberFormRef.value?.clearValidate()
}

async function handleSaveMember() {
  const valid = await memberFormRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    if (isEdit.value) {
      await updateMember({ ...memberForm.value })
      ElMessage.success('修改会员成功')
    } else {
      await addMemberApi({
        ...memberForm.value,
        shopId: 1,
        merchantId: 1,
        shopType: 100,
      })
      ElMessage.success('新增会员成功')
    }
    showAddDialog.value = false
    await loadMembers()
  } catch (e: any) {
    console.error(e)
    ElMessage.error(e?.response?.data?.msg || (isEdit.value ? '修改会员失败' : '新增会员失败'))
  } finally {
    saving.value = false
  }
}

async function handleDelete(row: any) {
  try {
    await ElMessageBox.confirm(`确认删除会员「${row.name || row.phone}」？`, '删除会员', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteMember([row.id])
    ElMessage.success('删除成功')
    selectedIds.value = []
    await loadMembers()
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.msg || '删除失败')
  }
}

async function handleBatchDelete() {
  if (selectedIds.value.length === 0) return
  try {
    await ElMessageBox.confirm(`确认删除选中的 ${selectedIds.value.length} 位会员？`, '批量删除会员', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteMember(selectedIds.value)
    ElMessage.success('批量删除成功')
    selectedIds.value = []
    await loadMembers()
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.msg || '批量删除失败')
  }
}

async function viewDetail(row: any) {
  currentMember.value = row
  showDetailDialog.value = true
  // 拉取最新详情，避免列表快照缺少注册时间等字段
  try {
    if (row.id) {
      const res: any = await getMember(row.id)
      if (res && res.id) currentMember.value = res
    }
  } catch {
    // 拉取失败时仍展示列表数据
  }
}
</script>

<style lang="scss" scoped>
.members-page {
  padding: 0;
}

.page-header {
  margin-bottom: 16px;

  .search-bar {
    display: flex;
    gap: 12px;
    align-items: center;

    .el-input {
      width: 240px;
    }
  }
}

.member-phone {
  color: #B4471D;
  cursor: pointer;
  font-weight: 500;

  &:hover {
    text-decoration: underline;
  }
}

.member-points {
  color: #B4471D;
  font-weight: 600;
}

.pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}

.member-detail {
  .detail-header {
    display: flex;
    align-items: center;
    gap: 20px;
    margin-bottom: 20px;
    padding: 20px;
    background: #f5f7fa;
    border-radius: 12px;

    .detail-info {
      h3 {
        margin: 0 0 8px;
        font-size: 20px;
        color: #303133;
      }

      .phone {
        margin: 0 0 8px;
        color: #909399;
      }
    }
  }
}
</style>
