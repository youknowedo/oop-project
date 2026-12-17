<!-- What the app stores about a person and who can see it. Keep in step with ARCHITECTURE.md. -->
<section
	class="grid gap-3 text-[14px] [&_h2]:mt-2 [&_h2]:text-[18px] [&_ul]:grid [&_ul]:gap-2 [&_ul]:pl-5"
	aria-labelledby="stored-heading"
>
	<h2 id="stored-heading">Vad som sparas om dig</h2>
	<ul>
		<li>
			<strong>Namn, nick, CID, e-postadress och profilbild</strong> hämtas från Gamma vid varje inloggning.
			Bilden ligger kvar hos Gamma, vi sparar bara adressen till den.
		</li>
		<li><strong>Matpreferenser</strong> om du har sparat några på din profil.</li>
		<li>
			<strong>Anmälningar och köplatser</strong> till events, med dina svar på eventens frågor, vald biljett
			och om du har betalat.
		</li>
		<li>
			<strong>När du checkade in</strong> på ett event. Vid dörren kan arrangören skanna din QR-kod från
			kårappen. Vi läser ditt CID ur den för att hitta din anmälan, och sparar inte koden.
		</li>
		<li><strong>Din roll</strong> i appen (student, arrangör eller admin) och när du samtyckte.</li>
		<li>
			<strong>Namnen på dina grupper i Gamma</strong>, hämtade vid inloggning och när du öppnar
			profilen. Är du med i en grupp kan du lägga upp event som den, och du är arrangör för alla
			event som gruppen arrangerar.
		</li>
		<li><strong>Inloggningar</strong> som en hashad nyckel med utgångstid.</li>
	</ul>
	<h2 id="visible-heading">Vem som kan se det</h2>
	<ul>
		<li>
			<strong>Du</strong> ser allt ovan på din profil.
		</li>
		<li>
			<strong>Arrangörer och admins</strong> för ett event ser namn och nick för alla som är anmälda eller
			köar, och vilka som har checkat in. Arrangörer ser också namn och nick på andra arrangörer av samma
			event.
		</li>
		<li>
			<strong>Andra som är inloggade</strong> ser ditt nick i deltagarlistan för event där du har fått
			en plats. Du kan dölja det för alla event på din profil. Då står det bara att en plats är tagen.
			De ser inte om du står i kö.
		</li>
		<li>
			<strong>Besökare som inte är inloggade</strong> ser ingenting om dig. E-postadressen visas aldrig
			i appen.
		</li>
		<li>
			<strong>De som driver tjänsten</strong> kan läsa databasen där allt ovan ligger.
		</li>
	</ul>
	<h2 id="basis-heading">Varför, och hur länge</h2>
	<ul>
		<li>
			Namn, nick, e-postadress och anmälningar behandlas för att du ska kunna anmäla dig till event
			och för att arrangörerna ska kunna genomföra dem. Rättslig grund: berättigat intresse (artikel
			6.1 f), eftersom sektionen behöver kunna ordna sina event. Du behöver inte samtycka till det,
			men du behöver kunna läsa den här informationen.
		</li>
		<li>
			Ditt nick visas i deltagarlistan för att man ska kunna se vilka andra som ska gå. Rättslig
			grund: berättigat intresse (artikel 6.1 f). Du kan invända genom att dölja ditt nick.
		</li>
		<li>
			Matpreferenser kan avslöja uppgifter om hälsa eller religion. De sparas därför bara om du
			samtycker till det (artikel 9.2 a), genom att fylla i dem och spara. Arrangörerna av event du
			är anmäld till, även event du anmälde dig till tidigare, kan se dem. Du kan ta tillbaka
			samtycket när som helst genom att ta bort alla val och spara på din profil, utan att ta bort
			kontot. Då raderas de.
		</li>
		<li>
			Uppgifterna sparas tills du tar bort ditt konto.
			<!-- TODO(team): bestäm gallringstid för anmälningar efter eventet (förslag 12 månader) och för inaktiva konton (förslag 24 månader, med varning 30 dagar innan). Texten måste stämma med vad servern faktiskt gör. -->
		</li>
		<li>
			Uppgifterna delas inte med någon utanför tjänsten, förutom att vi hämtar dina uppgifter från
			Gamma vid inloggning.
			<!-- TODO(team): ange hostingleverantör (personuppgiftsbiträde) och om Swish ska nämnas -->
		</li>
		<li>
			Personuppgiftsansvarig: IT-sektionen vid Chalmers.
			<!-- TODO(team): kontaktadress för frågor och klagomål, t.ex. dataskydd@chalmers.it -->
		</li>
	</ul>
	<h2 id="rights-heading">Dina rättigheter</h2>
	<p>Du har rätt att</p>
	<ul>
		<li>se vilka uppgifter vi har om dig, på din profil,</li>
		<li>rätta dem (namn och e-post hämtas från Gamma och ändras där),</li>
		<li>radera dem, genom att ta bort kontot (se nedan),</li>
		<li>invända mot behandlingen som bygger på berättigat intresse,</li>
		<li>begära att behandlingen begränsas.</li>
	</ul>
	<p>
		Du kan också klaga hos Integritetsskyddsmyndigheten (imy.se).
		<!-- TODO(team): lägg till "Skriv till <kontaktadress> så svarar vi inom en månad" och ev. dataexport när det finns -->
	</p>
	<h2 id="delete-heading">Radera dina uppgifter</h2>
	<p>
		Du kan när som helst ta bort ditt konto från din profil. Då raderas dina uppgifter,
		matpreferenser, inloggningar, anmälningar och köplatser. Events du har skapat finns kvar utan
		skapare.
	</p>
</section>
