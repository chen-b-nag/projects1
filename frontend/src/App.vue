<template>
  <div class="app-shell">
    <header class="site-header">
      <div class="container header-inner">
        <router-link to="/" class="brand">
          <span class="brand-mark">AI</span>
          <span class="brand-text">
            <strong>智选商城</strong>
            <small>AI MALL</small>
          </span>
        </router-link>

        <nav class="nav">
          <router-link to="/" exact-active-class="active">首页</router-link>
          <router-link to="/cart" active-class="active">购物车</router-link>
          <router-link to="/orders" active-class="active">我的订单</router-link>
        </nav>

        <div class="user-chip">
          <span class="dot"></span>
          Demo 用户
        </div>
      </div>
    </header>

    <main class="site-main">
      <router-view />
    </main>

    <footer class="site-footer">
      <div class="container">智选商城 · Spring Boot 3 + Vue 3 + Redis · 课程演示项目</div>
    </footer>
  </div>
</template>
