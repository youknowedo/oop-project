<!-- What the app stores about a person and who can see it. Keep in step with ARCHITECTURE.md. -->
<section class="info" aria-labelledby="stored-heading">
	<h2 id="stored-heading">Vad som sparas om dig</h2>
	<ul>
		<li>
			<strong>Namn, nick, e-postadress och profilbild</strong> hämtas från Gamma vid varje inloggning.
			Bilden ligger kvar hos Gamma, vi sparar bara adressen till den.
		</li>
		<li><strong>Matpreferenser</strong> om du har sparat några på din profil.</li>
		<li>
			<strong>Anmälningar och köplatser</strong> till events, med dina svar på eventens frågor, vald biljett
			och om du har betalat.
		</li>
		<li><strong>Din roll</strong> i appen (student, arrangör eller admin) och när du samtyckte.</li>
		<li>
			<strong>Inloggningar</strong> som en hashad nyckel med utgångstid. Dina grupper i Gamma sparas inte,
			de hämtas när du öppnar profilen.
		</li>
	</ul>
	<h2 id="visible-heading">Vem som kan se det</h2>
	<ul>
		<li>
			<strong>Du</strong> ser allt ovan på din profil.
		</li>
		<li>
			<strong>Arrangörer och admins</strong> för ett event ser namn och nick för alla som är anmälda eller
			köar. Arrangörer ser också namn och nick på andra arrangörer av samma event.
		</li>
		<li>
			<strong>Andra besökare</strong> ser ingenting om dig. E-postadressen visas aldrig i appen.
		</li>
		<li>
			<strong>De som driver tjänsten</strong> kan läsa databasen där allt ovan ligger.
		</li>
	</ul>
	<h2 id="basis-heading">Varför, och hur länge</h2>
	<ul>
		<li>
			Namn, nick och anmälningar behövs för att du ska kunna anmäla dig till event och för att
			arrangörerna ska kunna genomföra dem. Du behöver inte samtycka till det, men du behöver kunna
			läsa den här informationen.
		</li>
		<li>
			Matpreferenser sparas bara om du samtycker till det, i rutan där du anger dem. Du kan ta
			tillbaka samtycket när som helst.
		</li>
		<li>
			Uppgifterna sparas tills du tar bort ditt konto. <!-- TODO(team): bestäm en gallringstid för inaktiva konton -->
		</li>
		<li>
			Personuppgiftsansvarig: IT-sektionen vid Chalmers. <!-- TODO(team): kontaktadress för frågor och klagomål -->
		</li>
	</ul>
	<p>
		Du har rätt att se, rätta och radera dina uppgifter, och att klaga hos
		Integritetsskyddsmyndigheten.
	</p>
	<h2 id="delete-heading">Radera dina uppgifter</h2>
	<p>
		Du kan när som helst ta bort ditt konto från din profil. Då raderas dina uppgifter,
		matpreferenser, inloggningar, anmälningar och köplatser. Events du har skapat finns kvar utan
		skapare.
	</p>
</section>

<style>
	.info {
		display: grid;
		gap: 12px;
		font-size: 14px;
	}
	h2 {
		margin-top: 8px;
		font-size: 18px;
	}
	ul {
		display: grid;
		gap: 8px;
		padding-left: 20px;
	}
</style>
