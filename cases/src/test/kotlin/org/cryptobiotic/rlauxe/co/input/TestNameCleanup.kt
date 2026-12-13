package org.cryptobiotic.rlauxe.co.input

import org.cryptobiotic.rlauxe.co.input.Delegate.MartinMendez
import org.cryptobiotic.rlauxe.co.input.Delegate.Villasenor
import kotlin.test.Test
import kotlin.test.assertTrue

class TestNameCleanup {
    @Test
    fun testMendez() {
        // 2026-11-24T10:08:37	ERROR	CountyCardConverter:	no match on exportCandidateName 'MartÃ­n Mendez' from county Adams contest State Senator - District 21
        assertTrue(MartinMendez.matches("MartÃ\u00ADn Mendez"),"MartinMendez")
        assertTrue(Villasenor.matches("District Court Judge - 8th Judicial District - VillaseÃ±or"), "Villasenor")
    }
}

/*
,,,,,,,Joseph R. Biden / Kamala D. Harris,Donald J. Trump / Michael R. Pence,Don Blankenship / William Mohr,Bill Hammons / Eric Bodenstab,Howie Hawkins / Angela Nicole Walker,Blake Huber / Frank Atwood,"Jo Jorgensen / Jeremy ""Spike"" Cohen",Brian Carroll / Amar Patel,Mark Charles / Adrian Wallace,Phil Collins / Billy Joe Parker,"Roque ""Rocky"" De La Fuente / Darcy G. Richardson",Dario Hunter / Dawn Neptune Adams,Princess Khadijah Maryam Jacob-Fambro / Khadijah Maryam Jacob Sr.,Alyson Kennedy / Malcolm Jarrett,Joseph Kishore / Norissa Santa Cruz,Kyle Kenley Kopitke / Nathan Re Vo Sorenson,Gloria La Riva / Sunil Freeman,Joe McHugh / Elizabeth Storm,Brock Pierce / Karla Ballard,"Jordan ""Cancer"" Scott / Jennifer Tepool",Kanye West / Michelle Tidball,Write-in,Kasey Wells / Rachel Wells,Todd Cella / Timothy Bryan Cella,Tom Hoefling / Andy Prior,John W. Hickenlooper,Cory Gardner,Daniel Doyle,"Stephan ""Seku"" Evans",Raymon Anthony Doane,Write-in,Danny Skelly,Bruce Lohmiller,Michael Sanchez,Ike McCorkle,Ken Buck,Bruce Griffith,Laura Ireland,Steve House,Jason Crow,Jaimie Lynn Kulikowski,Norm Olsen,"Charles ""Casper"" Stockham",Ed Perlmutter,David Olszta,Ken Biles,Write-in,Steve Zorn,Karla Esser,Nancy Pallozzi,Richard Murray,Ilana Spiegel,Christopher E. Otwell,Nolbert Chavez,Dominick Moreno,Martín Mendez,Kevin Priola,Paula Dickerson,Kerrie Gutierrez,Dafna Michaelson Jenet,Yadira Caraveo,Adrienne Benavidez,Tony Caputo,Jason Chapman,Kyle Mullica,Mark Bromley,Rob Stutz,Shannon Bird,Roger Lehman,Rod Bockenfeld,Giugi Carminati,Kevin Gulbranson,Tim McCormack,Brian Mason,Eva Henry,"Alexander ""Skinny"" Winkler","Charles ""Chaz"" Tedesco",James K Treibert,Lynn Baca,Phil Covarrubias,Jamie Jeffery,Michael Mahoney,Mike S. Morris,Larry James Strock,Solara Antonopulos,James W. Kuemmerle,Jacklyn White,May Wescott,Yes,No,Yes,No,Yes,No,Yes,No,Yes,No,Yes,No,Yes,No,Yes,No,Yes,No,Yes,No,Yes,No,Yes,No,Yes,No,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against,Yes/For,No/Against
 */