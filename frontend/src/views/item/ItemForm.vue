<template>
  <div class="item-form">
    <h3>{{ isEdit ? '编辑商品' : '发布商品' }}</h3>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" class="form-body">
      <el-form-item label="分类" prop="categoryId">
        <el-select v-model="form.categoryId" placeholder="选择分类" style="width: 240px">
          <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="Number(c.id)" />
        </el-select>
      </el-form-item>

      <el-form-item label="标题" prop="title">
        <el-input v-model="form.title" :maxlength="ITEM_RULES.titleMax" show-word-limit style="width: 360px" />
      </el-form-item>

      <el-form-item label="摘要" prop="summary">
        <el-input v-model="form.summary" :maxlength="ITEM_RULES.summaryMax" show-word-limit style="width: 360px" placeholder="列表展示的简短摘要（可选）" />
      </el-form-item>

      <el-form-item label="价格" prop="price">
        <el-input v-model="form.price" placeholder="0.01 - 99999.99" style="width: 200px">
          <template #prefix>¥</template>
        </el-input>
      </el-form-item>

      <el-form-item label="成色" prop="conditionLevel">
        <el-select v-model="form.conditionLevel" style="width: 180px">
          <el-option label="全新" value="NEW" />
          <el-option label="几乎全新" value="LIKE_NEW" />
          <el-option label="良好" value="GOOD" />
          <el-option label="轻微使用" value="FAIR" />
        </el-select>
      </el-form-item>

      <el-form-item label="商品图片" prop="imageUrls">
        <el-upload
          :action="uploadAction"
          list-type="picture-card"
          :auto-upload="true"
          :show-file-list="false"
          :before-upload="beforeUpload"
          :http-request="customUpload"
          :disabled="form.imageUrls.length >= ITEM_RULES.imageMax"
        >
          <div v-if="form.imageUrls.length < ITEM_RULES.imageMax">
            <div class="upload-plus">+</div>
            <div>上传</div>
          </div>
        </el-upload>
        <div class="img-tip">1-9 张，JPG/JPEG/PNG/WebP，单张 ≤5MB</div>
        <div class="img-previews">
          <div v-for="(url, i) in form.imageUrls" :key="url" class="img-preview">
            <img :src="url" alt="" />
            <el-button link type="danger" size="small" @click="removeImage(i)">移除</el-button>
          </div>
        </div>
      </el-form-item>

      <el-form-item label="描述" prop="description">
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="8"
          :maxlength="ITEM_RULES.descriptionMax"
          show-word-limit
          placeholder="支持常规排版，请勿插入脚本或外链脚本"
        />
      </el-form-item>

      <el-form-item>
        <el-button type="primary" :loading="submitting" @click="onSubmit">
          {{ isEdit ? '保存修改' : '提交发布' }}
        </el-button>
        <el-button @click="onCancel">取消</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { createItem, updateItem, uploadItemImage, fetchCategories, fetchMyItem } from '@/api/item'
import { ITEM_RULES, type Category, type ItemUpsertPayload } from '@/types/item'

const route = useRoute()
const router = useRouter()
const formRef = ref<FormInstance>()
const categories = ref<Category[]>([])
const submitting = ref(false)

const editId = ref<string>('')
const isEdit = computed(() => !!route.params.id)
editId.value = String(route.params.id ?? '')

const form = reactive<ItemUpsertPayload>({
  categoryId: '',
  title: '',
  summary: '',
  description: '',
  price: '',
  conditionLevel: 'GOOD',
  imageUrls: [],
})

const rules: FormRules<typeof form> = {
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],
  title: [
    { required: true, message: '请输入标题', trigger: 'blur' },
    { min: ITEM_RULES.titleMin, max: ITEM_RULES.titleMax, message: '标题 2-80 个字符', trigger: 'blur' },
  ],
  price: [
    { required: true, message: '请输入价格', trigger: 'blur' },
    { pattern: /^\d+(\.\d{1,2})?$/, message: '价格需为两位以内小数', trigger: 'blur' },
    {
      validator: (_r, v, cb) => {
        const n = Number(v)
        if (Number.isNaN(n)) return cb(new Error('价格格式错误'))
        if (n < ITEM_RULES.priceMin || n > ITEM_RULES.priceMax) return cb(new Error('价格超出范围'))
        cb()
      },
      trigger: 'blur',
    },
  ],
  imageUrls: [
    {
      validator: (_r, v: string[], cb) => {
        if (v.length < ITEM_RULES.imageMin) return cb(new Error('至少上传 1 张图片'))
        if (v.length > ITEM_RULES.imageMax) return cb(new Error('最多 9 张图片'))
        cb()
      },
      trigger: 'change',
    },
  ],
  description: [
    { required: true, message: '请填写商品描述', trigger: 'blur' },
    { max: ITEM_RULES.descriptionMax, message: '描述不超过 50000 字符', trigger: 'blur' },
  ],
}

// 上传占位：真实上传走后端 /items/images；此处仅为 el-upload 占位 action
const uploadAction = '#upload'

function beforeUpload(file: File): boolean {
  const okType = (ITEM_RULES.imageTypes as readonly string[]).includes(file.type)
  const okSize = file.size / 1024 / 1024 <= ITEM_RULES.imageMaxSizeMB
  if (!okType) {
    ElMessage.error('仅支持 JPG/JPEG/PNG/WebP')
    return false
  }
  if (!okSize) {
    ElMessage.error('单张图片不超过 5MB')
    return false
  }
  return true
}

async function customUpload(options: { file: File }) {
  try {
    const res = await uploadItemImage(options.file)
    form.imageUrls.push(res.url)
  } catch {
    ElMessage.error('图片上传失败')
  }
}

function removeImage(i: number) {
  form.imageUrls.splice(i, 1)
}

async function onSubmit() {
  await formRef.value?.validate()
  submitting.value = true
  try {
    const payload: ItemUpsertPayload = { ...form }
    if (isEdit.value) {
      await updateItem(editId.value, payload)
      ElMessage.success('商品已更新')
    } else {
      await createItem(payload)
      ElMessage.success('商品已发布')
    }
    router.push('/my/items')
  } catch {
    // 错误提示已由 http 拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

function onCancel() {
  router.back()
}

onMounted(async () => {
  try {
    categories.value = await fetchCategories()
  } catch {
    // 分类加载失败不阻断表单
  }
  if (isEdit.value) {
    try {
      const detail = await fetchMyItem(editId.value)
      form.categoryId = detail.categoryId ?? ''
      form.title = detail.title
      form.summary = detail.summary || ''
      form.price = detail.price
      form.conditionLevel = detail.conditionLevel
      form.description = detail.descriptionHtml
      form.imageUrls = detail.images.map((image) => image.url)
    } catch {
      ElMessage.error('商品信息加载失败，请返回重试')
    }
  }
})
</script>

<style scoped>
.form-body { max-width: 640px; }
.img-tip { color: #999; font-size: 12px; margin: 4px 0 10px; }
.img-previews { display: flex; gap: 10px; flex-wrap: wrap; }
.img-preview { width: 96px; }
.img-preview img { width: 96px; height: 96px; object-fit: cover; border-radius: 6px; }
.upload-plus { font-size: 22px; color: #999; }
</style>
