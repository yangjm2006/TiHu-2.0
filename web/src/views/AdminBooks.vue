<script setup lang="ts">
import { computed, ref } from 'vue'
import PageControls from '../components/PageControls.vue'
import { usePage } from '../composables/usePage'
import type { Book } from '../models/catalog'
import { archiveBook, createTag, fetchBooks, saveBook, type BookInput } from '../services/catalog'
import { compressCover } from '../services/local-image'
import { requestError } from '../services/request'

const keyword = ref('')
const appliedKeyword = ref('')
const { page, data, loading, error, reload } = usePage(appliedKeyword, (keyword, page, signal) =>
  fetchBooks({ keyword, page, sort: 'default', tag: '' }, signal))
const form = ref<(Omit<BookInput, 'tags'> & { id?: string; tags: string })>()
const newTag = ref('')
const operation = ref<'cover' | 'request' | null>(null)
const pending = computed(() => operation.value !== null)
const actionError = ref('')
const notice = ref('')
const coverFile = ref<HTMLInputElement>()
const coverError = ref('')
const coverUrl = computed({
  get: () => {
    const cover = form.value?.cover ?? ''
    return cover.startsWith('data:image/') ? '' : cover
  },
  set: setCover,
})

function setCover(cover: string) {
  if (form.value) form.value.cover = cover
  coverError.value = ''
}

async function pickCover(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  const draft = form.value
  if (!file || !draft || pending.value) return
  operation.value = 'cover'
  coverError.value = ''
  try {
    draft.cover = await compressCover(file)
  } catch (cause) {
    coverError.value = requestError(cause)
  } finally {
    operation.value = null
  }
}

function edit(book?: Book) {
  form.value = {
    id: book?.id,
    title: book?.title ?? '',
    author: book?.author ?? '',
    isbn: book?.isbn ?? '',
    description: book?.description ?? '',
    cover: book?.cover ?? '',
    tags: book?.tags?.join('，') ?? '',
  }
  notice.value = ''
  actionError.value = ''
  coverError.value = ''
}

async function perform(action: () => Promise<unknown>, message: string) {
  if (pending.value) return
  operation.value = 'request'
  notice.value = ''
  actionError.value = ''
  try {
    await action()
    notice.value = message
  } catch (cause) {
    actionError.value = requestError(cause)
  } finally {
    operation.value = null
  }
}

function save() {
  if (!form.value) return
  const { id, title, author, isbn, description, cover, tags } = form.value
  const labels = [...new Set(tags.split(/[,，]/).map(tag => tag.trim()).filter(Boolean))]
  if (!title.trim() || labels.some(tag => tag.length > 50)) {
    actionError.value = '请输入书名，并将每个标签限制在 50 个字符内。'
    return
  }
  void perform(async () => {
    await saveBook({
      title: title.trim(), author: author.trim(), isbn: isbn.trim(),
      description: description.trim(), cover: cover.trim(), tags: labels,
    }, id)
    form.value = undefined
    reload()
  }, '图书已保存。')
}

function archive(book: Book) {
  if (!confirm(`下架《${book.title}》并从现有书单中移除它？`)) return
  void perform(async () => {
    await archiveBook(book.id)
    if (form.value?.id === book.id) form.value = undefined
    reload()
  }, '图书已下架。')
}

function addTag() {
  const name = newTag.value.trim()
  if (!name) return
  void perform(async () => { await createTag(name); newTag.value = '' }, '标签已创建。')
}
</script>

<template>
  <section v-keep-height="loading" class="shell list-page">
    <div class="section-heading">
      <h1>图书管理</h1>
      <button class="primary-button" :disabled="pending" @click="edit()">新增图书</button>
    </div>
    <div class="inline-actions admin-tools">
      <form class="inline-actions" @submit.prevent="appliedKeyword = keyword.trim()">
        <label class="sr-only" for="admin-search">书名</label>
        <input id="admin-search" v-model="keyword" type="search" placeholder="搜索书名或作者" />
        <button class="secondary-button">搜索</button>
      </form>
      <form class="inline-actions" @submit.prevent="addTag">
        <label class="sr-only" for="new-tag">新标签</label>
        <input id="new-tag" v-model="newTag" maxlength="50" placeholder="新标签名称" required />
        <button class="secondary-button" :disabled="pending">创建标签</button>
      </form>
    </div>

    <form v-if="form" :key="form.id ?? 'new'" class="form-panel list-form" @submit.prevent="save">
      <h2>{{ form.id ? '编辑图书' : '新增图书' }}</h2>
      <fieldset :disabled="pending" class="book-fields">
        <label class="form-field">书名<input v-model="form.title" required maxlength="200" /></label>
        <label class="form-field">作者<input v-model="form.author" maxlength="100" /></label>
        <label class="form-field">ISBN<input v-model="form.isbn" maxlength="50" /></label>
        <label class="form-field">标签<input v-model="form.tags" placeholder="用逗号分隔" /></label>
        <div class="form-field" role="group" aria-labelledby="cover-label">
          <span id="cover-label">图书封面</span>
          <div class="inline-actions">
            <img v-if="form.cover.trim()" class="cover-preview" :src="form.cover.trim()" alt="图书封面预览" />
            <input ref="coverFile" type="file" accept="image/*" hidden @change="pickCover" />
            <button type="button" class="secondary-button" aria-describedby="cover-hint" @click="coverFile?.click()">
              {{ operation === 'cover' ? '正在处理图片…' : form.cover ? '更换封面' : '选择本地图片' }}
            </button>
            <button v-if="form.cover" type="button" class="text-button" @click="setCover('')">移除封面</button>
          </div>
          <small id="cover-hint" class="muted">图片最大 10 MB，按原比例压缩。</small>
          <p v-if="coverError" class="form-error" role="alert">{{ coverError }}</p>
          <details class="settings-more">
            <summary>使用图片网址</summary>
            <input v-model="coverUrl" type="text" inputmode="url" aria-label="封面图片网址" placeholder="https://" />
          </details>
        </div>
        <label class="form-field">简介<textarea v-model="form.description" rows="4" maxlength="8000" /></label>
      </fieldset>
      <div class="inline-actions">
        <button class="primary-button" :disabled="pending">保存图书</button>
        <button type="button" class="text-button" :disabled="pending" @click="form = undefined">取消</button>
      </div>
    </form>
    <p v-if="notice" class="feedback" role="status">{{ notice }}</p>
    <p v-if="actionError" class="form-error feedback" role="alert">{{ actionError }}</p>
    <p v-if="loading" class="state-panel" role="status">正在加载图书…</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}</p><button class="secondary-button" @click="reload">重试</button>
    </div>
    <p v-else-if="!data?.records.length" class="state-panel">没有匹配的图书。</p>
    <template v-else>
      <ul class="list-books">
        <li v-for="book in data.records" :key="book.id">
          <div>
            <RouterLink :to="{ name: 'book', params: { id: book.id } }">{{ book.title }}</RouterLink>
            <p v-if="book.author" class="muted">{{ book.author }}</p>
          </div>
          <div class="inline-actions">
            <button class="text-button" :disabled="pending" @click="edit(book)">编辑</button>
            <button class="danger-button" :disabled="pending" @click="archive(book)">下架</button>
          </div>
        </li>
      </ul>
      <PageControls v-model="page" :pages="data.pages" />
    </template>
  </section>
</template>

<style scoped>
.cover-preview {
  width: 84px;
  height: 112px;
  object-fit: contain;
  border-radius: var(--radius-s);
  background: var(--color-paper-2);
}
</style>
