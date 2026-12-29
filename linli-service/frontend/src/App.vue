<script setup>
import { useAuth } from './api'
import Auth from './Auth.vue'
import Shell from './Shell.vue'
const auth = useAuth()
</script>
<template><Shell v-if="auth.user" :key="auth.user.id" /><Auth v-else /></template>
