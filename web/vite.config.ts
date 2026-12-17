import adapter from '@sveltejs/adapter-node';
import { sveltekit } from '@sveltejs/kit/vite';
import tailwindcss from '@tailwindcss/vite';
import { defineConfig } from 'vite';

export default defineConfig({
	server: {
		proxy: {
			'/api': 'http://localhost:8080'
		}
	},
	/**
	 * The table package imports its own .svelte.js files without the extension. Node cannot resolve
	 * those, so Vite bundles the package instead of loading it as it is.
	 */
	ssr: { noExternal: ['@tanstack/svelte-table'] },
	plugins: [
		tailwindcss(),
		sveltekit({
			compilerOptions: {
				/** Force runes mode for the project, except for libraries. Can be removed in svelte 6. */
				runes: ({ filename }) =>
					filename.split(/[/\\]/).includes('node_modules') ? undefined : true
			},

			adapter: adapter()
		})
	]
});
