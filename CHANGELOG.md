# Changelog

<!--
  HOW TO PUBLISH A VERSION

  1. The top section describes the version to come, under the heading "Next version".
  2. To publish it, replace that heading:
         ## v1.2.0           every app
         ## Clock v1.2.1     the clock alone: only the clock offers an update
         ## v1.3.0-beta      pre-release
     Several apps alone: one section each.
  3. Push (or merge) this file to main: the release starts by itself.

  Nothing is published while the top heading is not a version. The text of a section becomes the notes of its
  version (GitHub, the apps, the site). See docs/publier.md.

  Sections, as in LastStats: ### Highlights, ### Improvements, ### Fixes, ### Website.
-->

## Next version

### Improvements
- **Map:** the zoom changes smoothly and stays close all the way round a roundabout
- **Map:** the voice finishes its sentences and says less; a "Less talkative voice" setting keeps it to the essentials
- **Map:** buildings, alerts and buttons fade in instead of popping up
- **Map:** spares the battery: the map is drawn at most 60 times a second, and the position, compass and music rest when the app is left outside a trip

### Fixes
- **Map:** the arrow of the roundabout sign stands clear of the ring
- **Map:** the name of the road is no longer cut short when parking is offered

## Map v1.3.1

### Improvements
- **Map:** the map follows the way you travel: no footpaths at the wheel, cycle lanes on a bicycle, clear paths on foot
- **Map:** stops have their own sign and colour, with the icon of the place
- **Map:** the next road is named in a Material You chip; it can be hidden, or show the distance or an arrow
- **Map:** the turn arrow is white, fills the route and always stays on top
- **Map:** a new search bar with a single cross, themed buttons and no more shadows

### Fixes
- **Map:** the road name points at the road to take, never covers your way and no longer jumps about
- **Map:** convoy: leaving really leaves, and cars find each other again after a lost connection
- **Map:** walking routes no longer zigzag along every kerb

## v1.3.0

### Improvements
- **Map:** a softer route colour in the light theme

### Fixes
- **All apps:** what is new in a version keeps its formatting: highlight, underline, tables, lists and links

## Weather v1.1.1

### Fixes
- Weather: with no town yet, the search field is ready to type as soon as the Places page opens.

## Librairy v1.1.1

### Fixes
- **Librairy on Windows:** installers in .msi form now open
- **Librairy:** when GitHub asks to wait, apps are no longer shown as having no file

## Map v1.2.0

### Highlights
- **Map:** 3D buildings in open areas, a flat map in dense town centres, the name of the next road on a signpost pointing the way
- **Map:** save a trip for a chosen day, with a reminder on Android (to turn on in the settings)
- **Map:** on long trips, suggested stops to refuel, charge or rest (to turn on in the settings)

### Improvements
- **Map:** motorway exits with their number, direction and the lanes to take
- **Map:** danger zones and road events on one short line
- **Map:** a clean flat route line and clearer colours in the light theme
- **Map:** new direction arrows that show the way not to take, and roundabouts with their real exit
- **Map:** the voice says "second exit" in full and starts sooner
- **Map:** closer view at junctions in town, road name kept off the junction, softer danger zones
- **Map:** the view from above is now slightly tilted and calm
- **Map:** settings split into four clear pages
- **Map:** fast chargers from the official French list, with their power

### Fixes
- **Map:** 3D buildings no longer flicker, and cost less to draw
- **Map:** a very imprecise position no longer moves the guidance

## v1.1.0

### Highlights
- **Librairy:** a new "Discover" tab searches GitHub, GitLab, Codeberg and F-Droid, or takes a pasted address, and adds apps to your list
- **Librairy:** a new "Storage" tab shows the room the apps take, clears kept installers, and apps can be removed on computers too
- **Librairy:** LastStats is in the list, updated from its own releases

### Improvements
- **Librairy:** redesigned list with filters and one page per app
- **All apps:** an app can now get its own update, without the others
- Picked items look the same in every app, with a count above the list.
- Vibrations now feel different for a switch turned on or off.
- Nothing design closer to Nothing's own apps: black pages, serif titles, tighter corners, a ring around picked items, lists as one card with thin lines, separate dialog buttons.
- Nothing design: you can now import your own title font too.

### Fixes
- **Computers:** dates, times and decimals follow your language again (French showed "1.5" and "2026-12-30")
- **Map on iPhone:** guidance and its voice go on with the screen locked
- **Map on iPhone:** sharing opens the share sheet instead of only copying

## v1.0.1

### Improvements
- **Map:** the music buttons show the album cover on play and the title alone underneath
- **Map:** the trip simulation button is gone; "Start" guides you for real

## v1.0.0

First version of the suite: seven apps for Android, Windows, Linux, macOS and iPhone, free and without ads.

### Highlights
- **Librairy:** the main app, which installs the others and keeps them up to date
- **Calculator:** exact results, scientific mode, history, unit and currency converter, date calculation, bill splitting with a tip
- **Clock:** alarms, world clock with more than 4,400 cities, timers with your recent durations, stopwatch and Android widgets
- **Weather:** 16-day forecast, rain for the next two hours, air quality, pollen, alerts, radar and an optional morning forecast on Android
- **Voice recorder:** background recording, markers, trimming, and transcription done on the device
- **Files:** explorer with trash, archives, search, space analysis, viewers for documents, pictures and videos, Google Drive, OneDrive and folders synced with the cloud
- **Map:** places, routes by car, bike, foot and public transport, voice guidance with the position on the lock screen, Android Auto, danger zones, downloadable maps, trip statistics, live sharing and convoy mode (in testing)
- **Two styles:** Material You or Nothing in every app except Map
- **Backup:** each app saves and restores its data, and Librairy saves the whole suite at once (Android and computers)

### Improvements
- **Built-in updates:** each app looks for new versions, takes the file made for your device and keeps the list of older versions
- **Swipe to delete:** the same gesture everywhere, with "Undo"; a small move deletes nothing
- **Newspaper font:** in the Nothing style, an optional serif for big numbers and titles; the calculator uses it on its keys too
- **Map:** 3D buildings, brand logos, filters, speed bumps and level crossings, your own places, usual trips and contacts on the map (optional), elevation and shared bikes, natural voices
- **Ten languages**

### Website
- Download site with the file recommended for your device and the list of every version
