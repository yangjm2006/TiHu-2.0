import { createApp } from 'vue'
import App from './App.vue'
import { router } from './router'
import { pinia } from './stores'
import { keepHeight } from './directives/keepHeight'
import './styles/index.scss'
import './sky'
import { fishMask, randomFishKind } from './models/fish'

// 加载动画和页脚里的小鱼是 CSS mask，造型从几种鱼里随机挑：页脚两条各不相同，加载的那条每次切换页面换一种。
const rootStyle = document.documentElement.style
const footerKind = randomFishKind()
rootStyle.setProperty('--fish-mask-a', fishMask(footerKind))
rootStyle.setProperty('--fish-mask-b', fishMask(randomFishKind(footerKind)))
const rollLoaderFish = () => rootStyle.setProperty('--fish-mask-loader', fishMask(randomFishKind()))
rollLoaderFish()
router.afterEach(rollLoaderFish)

createApp(App).use(pinia).use(router).directive('keep-height', keepHeight).mount('#app')
