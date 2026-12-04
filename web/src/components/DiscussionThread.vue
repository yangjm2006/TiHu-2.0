<script setup lang="ts">
import { ref } from 'vue'
import DiscussionCommentItem from './DiscussionCommentItem.vue'
import PageControls from './PageControls.vue'
import { usePage } from '../composables/usePage'
import type { DiscussionComment } from '../models/discussion'
import { fetchDiscussionReplies } from '../services/discussion'

const props = defineProps<{ postId: string; comment: DiscussionComment }>()
const emit = defineEmits<{ changed: [countChange: number] }>()
const expanded = ref(false)
const { page, data, loading, error, reload, reloadInBackground } = usePage(expanded, (open, page, signal) =>
  open ? fetchDiscussionReplies(props.postId, props.comment.id, page, signal)
    : Promise.resolve({ records: [], total: 0, pages: 0 }),
)

function replied() {
  if (!expanded.value) expanded.value = true
  else if (page.value !== 1) page.value = 1
  else reloadInBackground()
  emit('changed', 1)
}

function changed(count: number) {
  reloadInBackground()
  emit('changed', count)
}
</script>

<template>
  <li class="discussion-card discussion-thread">
    <DiscussionCommentItem :post-id="postId" :comment="comment" @replied="replied" @changed="emit('changed', $event)" />
    <button v-if="comment.replies || expanded" type="button" class="text-button discussion-replies-toggle"
      :aria-expanded="expanded" :aria-controls="`discussion-replies-${comment.id}`" @click="expanded = !expanded">
      {{ expanded ? '收起回复' : `查看 ${comment.replies} 条回复` }}
    </button>
    <div v-if="expanded" v-keep-height="loading" :id="`discussion-replies-${comment.id}`" class="discussion-replies">
      <p v-if="loading" class="muted" role="status">正在加载回复…</p>
      <div v-else-if="error">
        <p class="form-error" role="alert">{{ error }}</p>
        <button type="button" class="text-button" @click="reload">重新加载</button>
      </div>
      <p v-else-if="!data?.records.length" class="muted">还没有回复。</p>
      <template v-else>
        <ul class="discussion-list">
          <li v-for="reply in data.records" :key="reply.id">
            <DiscussionCommentItem :post-id="postId" :comment="reply" @replied="replied" @changed="changed" />
          </li>
        </ul>
        <PageControls v-model="page" :pages="data.pages" :label="`评论 ${comment.id} 的回复分页`" />
      </template>
    </div>
  </li>
</template>
