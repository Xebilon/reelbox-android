StreamMe **2.1a** fixes the bugs found while testing 2.1 on real devices, takes each channel's guide from whichever version really has one, and adds terms of use. StreamMe is now open source under the GNU GPL version 3.

### Fixed
- **Search finds channels however the name is written:** *tv4* finds both *TV4* and *TV 4*. Spaces, dashes and dots don't count, which helps a lot with voice search.
- **Watch trailer** no longer opens the wrong video. YouTube searches for the title, the year and "trailer", and every film and series has the button.
- **No more "You're offline" while you're online.** StreamMe first checks that your provider really can't be reached, and takes the notice away as soon as anything gets through.
- **The guide for every version of a channel:** an HD, HEVC or SD version without its own guide asks the other versions in turn until one has listings, in the channel list, the TV guide and the player. StreamMe remembers which version worked, so next time it goes straight there.
- **The version list shows which versions really have a guide**, and StreamMe tells you once when channels have no guide at all: you can add a guide of your own (XMLTV). StreamMe doesn't provide one.

### Changed
- **Terms of use:** the first time, StreamMe says what it is: a player only, with no channels, films or series of its own and no link to any provider. You press *I understand* once on each device. *Terms of use*, *Privacy* and *Open-source licences* are in Settings → App → About.
- **No longer beta**, confirmed on real devices: sound with the screen off, downloads, TV programmes in search and voice search.
