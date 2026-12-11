export const sortOptions = {
	'start-asc': 'Starttid, tidigast först',
	'start-desc': 'Starttid, senast först',
	'name-asc': 'Namn, A–Ö',
	'name-desc': 'Namn, Ö–A',
	'price-asc': 'Pris, lägst först',
	'price-desc': 'Pris, högst först'
};

export type SortOrder = keyof typeof sortOptions;

export const defaultSort: SortOrder = 'start-asc';
