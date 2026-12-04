<script setup lang="ts">
import LakeScene from '../components/LakeScene.vue'

const webTeam = [
  {
    role: '项目总负责人',
    work: '统筹需求、任务分配和开发进度，组织联调与上线验收。负责网站域名注册与解析，将 TiHu 部署到云服务器，并验证公网访问。',
  },
  {
    role: '前端负责人',
    work: '负责图书检索、个人书架、社区讨论和站内私信等页面的布局与交互，适配电脑和手机屏幕。对接后端接口，完善加载、空结果和操作失败时的提示。',
  },
  {
    role: '后端负责人',
    work: '负责数据库设计、业务逻辑与接口开发，支撑图书查询、阅读状态管理、书评发布和私信收发。与前端约定接口参数和返回格式，排查联调中的数据问题。',
  },
  {
    role: '测试工程师',
    work: '编写并执行测试用例，验证从搜索图书、加入书架到更新阅读状态的完整流程，覆盖空结果、重复提交等情况。记录缺陷和复现步骤，修复后开展回归测试。',
  },
  {
    role: '安全工程师',
    work: '检查账号认证、访问权限及敏感配置，重点核查私信是否仅对会话双方可见、普通用户能否越权操作，以及数据库凭据是否妥善保管。配合开发人员复核修复结果。',
  },
]

const desktopTeam = [
  { role: '项目统筹', work: '确定功能范围与开发节奏，负责测试和问题修复。' },
  { role: '后端开发', work: '制定接口规范，负责统一响应、异常处理和前后端联调。' },
  { role: '数据设计', work: '设计 MySQL 表结构和核心数据模型，负责 Redis 辅助功能和项目报告。' },
  { role: '桌面端开发', work: '负责 JavaFX 界面、FXML 布局、主题配色和交互。' },
]

const teams = [
  { title: 'TiHu 2.0 团队', headingId: 'web-team-heading', members: webTeam },
  { title: 'TiHu 1.0 团队', headingId: 'contributors-heading', members: desktopTeam },
]
</script>

<template>
  <section class="team-intro">
    <div class="shell">
      <p class="eyebrow">筑巢的人</p>
      <h1>项目团队</h1>
      <p class="description">TiHu 最早栖息在 JavaFX 桌面应用里。2.0 把图书检索、书评讨论和书单分享带到了浏览器，像鹈鹕从小池塘飞向了更开阔的湖面。</p>
    </div>
    <LakeScene compact />
  </section>
  <section v-for="team in teams" :key="team.headingId" class="shell list-page" :aria-labelledby="team.headingId">
    <h2 :id="team.headingId">{{ team.title }}</h2>
    <ul class="list-grid team-grid" role="list">
      <li v-for="person in team.members" :key="person.role" class="list-card team-member">
        <h3>{{ person.role }}</h3>
        <p class="description muted">{{ person.work }}</p>
      </li>
    </ul>
  </section>
</template>
