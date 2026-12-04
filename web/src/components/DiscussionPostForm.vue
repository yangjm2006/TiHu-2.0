<script setup lang="ts">
import { onMounted, ref } from 'vue'
import type { DiscussionPostInput } from '../models/discussion'

const props = defineProps<{ initial?: DiscussionPostInput; pending: boolean; error: string }>()
const emit = defineEmits<{ save: [input: DiscussionPostInput]; cancel: [] }>()
const title = ref(props.initial?.title ?? '')
const content = ref(props.initial?.content ?? '')
const titleField = ref<HTMLInputElement>()

onMounted(() => titleField.value?.focus())
</script>

<template>
  <form class="form-panel discussion-form" @submit.prevent="emit('save', { title: title.trim(), content: content.trim() })">
    <label class="form-field">
      <span>帖子标题</span>
      <input ref="titleField" v-model="title" maxlength="100" :disabled="pending" required />
    </label>
    <label class="form-field">
      <span>正文</span>
      <textarea v-model="content" rows="6" maxlength="6000" :disabled="pending" required />
    </label>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <div class="inline-actions">
      <button class="primary-button" :disabled="pending || !title.trim() || !content.trim()">
        {{ initial ? '保存修改' : '发布帖子' }}
      </button>
      <button type="button" class="text-button" :disabled="pending" @click="emit('cancel')">取消</button>
    </div>
  </form>
</template>
