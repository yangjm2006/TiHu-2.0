<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import DiscussionByline from './DiscussionByline.vue'
import type { DiscussionComment, DiscussionLike } from '../models/discussion'
import {
  editDiscussionComment, publishDiscussionComment, removeDiscussionComment, setDiscussionCommentLike,
} from '../services/discussion'
import { requestError } from '../services/request'
import { useSession } from '../stores/session'

const props = defineProps<{ postId: string; comment: DiscussionComment }>()
const emit = defineEmits<{ replied: []; changed: [countChange: number] }>()
const session = useSession()
const action = ref<'reply' | 'edit'>()
const draft = ref('')
const editor = ref<HTMLTextAreaElement>()
const pending = ref(false)
const error = ref('')
const updatedReaction = ref<DiscussionLike>()
const reaction = computed(() => updatedReaction.value ?? props.comment)
const ownComment = computed(() => !!session.user && props.comment.author?.id === session.user.id)

watch(() => props.comment, () => { updatedReaction.value = undefined })

async function open(next: 'reply' | 'edit') {
  action.value = next
  error.value = ''
  draft.value = next === 'edit' ? props.comment.content ?? '' : ''
  await nextTick()
  editor.value?.focus()
}

function close() {
  action.value = undefined
  error.value = ''
}

async function perform(work: () => Promise<void>) {
  if (pending.value) return
  pending.value = true
  error.value = ''
  try { await work() }
  catch (cause) { error.value = requestError(cause) }
  finally { pending.value = false }
}

function save() {
  const content = draft.value.trim()
  if (!content) return
  const editing = action.value === 'edit'
  void perform(async () => {
    if (editing) {
      await editDiscussionComment(props.postId, props.comment.id, content)
      emit('changed', 0)
    } else {
      await publishDiscussionComment(props.postId, content, props.comment.id)
      emit('replied')
    }
    close()
  })
}

function like() {
  void perform(async () => {
    updatedReaction.value = await setDiscussionCommentLike(props.postId, props.comment.id, !reaction.value.liked)
  })
}

function remove() {
  if (!confirm('删除这条评论？已有回复会保留。')) return
  void perform(async () => {
    await removeDiscussionComment(props.postId, props.comment.id)
    emit('changed', -1)
  })
}
</script>

<template>
  <div class="discussion-comment">
    <p v-if="comment.deleted" class="muted">该评论已删除</p>
    <template v-else>
      <DiscussionByline :author="comment.author" :create-time="comment.createTime" :edit-time="comment.editTime"
        :reply-to="comment.parentId ? comment.replyTo || '原评论' : undefined" />
      <p class="discussion-text">{{ comment.content }}</p>
      <div v-if="session.user" class="inline-actions discussion-comment-actions">
        <button type="button" class="secondary-button discussion-like" :aria-pressed="reaction.liked" :disabled="pending"
          @click="like">{{ reaction.liked ? '已点赞' : '点赞' }} {{ reaction.likes }}</button>
        <button type="button" class="text-button" :disabled="pending" @click="open('reply')">回复</button>
        <button v-if="ownComment" type="button" class="text-button" :disabled="pending" @click="open('edit')">编辑</button>
        <button v-if="ownComment || session.user.role === 'ADMIN'" type="button" class="text-button"
          :disabled="pending" @click="remove">删除</button>
      </div>
      <p v-else class="muted discussion-comment-likes">{{ reaction.likes }} 个赞</p>

      <form v-if="action && session.user" class="discussion-inline-form" @submit.prevent="save">
        <label class="form-field">
          <span>{{ action === 'edit' ? '编辑评论' : `回复 ${comment.author?.username ?? '已注销读者'}` }}</span>
          <textarea ref="editor" v-model="draft" rows="3" maxlength="1000" required :disabled="pending" />
        </label>
        <div class="inline-actions">
          <button class="primary-button" :disabled="pending || !draft.trim()">
            {{ action === 'edit' ? '保存修改' : '发送回复' }}
          </button>
          <button type="button" class="text-button" :disabled="pending" @click="close">取消</button>
        </div>
      </form>
      <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    </template>
  </div>
</template>
