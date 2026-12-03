
<script lang="ts">
    import { onMount } from 'svelte';

    let { startsAt,
        endsAt 
    }: { 
        startsAt: string;
        endsAt: string;
    } = $props();

    let now = $state(Date.now());

    onMount(() => {
        const interval = setInterval(() => {
            now = Date.now();
        }, 1000);

        return () => clearInterval(interval);
    });

    let startTime = $derived(Date.parse(startsAt)); 
    let endTime = $derived(Date.parse(endsAt));  
    
    let remainingMs = $derived(Math.max(0, startTime - now ));
   
    let days = $derived(Math.floor(remainingMs / 86400000));
    let hours = $derived(Math.floor((remainingMs / 3600000) % 24));
    let minutes = $derived(Math.floor((remainingMs / 60000) % 60));
    let seconds = $derived(Math.floor((remainingMs / 1000) % 60));
</script>

<div class="countdown">
    {#if now < startTime}
        <span>
        Startar om: {days}d {hours}h {minutes}m {seconds}s 
        </span>
    {:else if now < endTime}
        <span> Eventent pågår!</span>
    {:else}
           <span> Eventet har avslutats</span>
    {/if}
</div>

<style>
    .countdown {
        font-size: 15px;
        font-weight: 600;
        color: var(--brand-dark);
        margin-top: 12px;
    }
</style>
