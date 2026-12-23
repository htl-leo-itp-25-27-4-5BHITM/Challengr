import Foundation

/// Rahmengeschichte „Der Challengr-Blitz“ und die Kapitel der Figuren.
/// Nur App-Texte – der Server weiß davon nichts.
enum ChallengrStory {
    struct Page: Identifiable {
        let title: String
        let text: String
        let systemImage: String
        var id: String { title }
    }

    static let title = String(localized: "Der Challengr-Blitz")

    static let intro: [Page] = [
        Page(title: String(localized: "DER BLITZ"),
             text: String(localized: "Eines Nachts schlug ein gelber Blitz mitten in der Stadt ein. Seitdem flackert er über den Dächern – und er hat Risse geöffnet. Risse in andere Zeiten und Welten."),
             systemImage: "bolt.fill"),
        Page(title: String(localized: "DIE RISSE"),
             text: String(localized: "Durch die Risse stolpern Kämpfer aus allen Epochen: ein Ritter, ein Wikinger, ein Samurai, ein Ninja, ein Zauberer, ein Pirat. Alle wollen dasselbe: zurück nach Hause."),
             systemImage: "sparkles"),
        Page(title: String(localized: "DIE LIGA"),
             text: String(localized: "Der Blitz lässt nur gehen, wer ihn auflädt – nicht mit Schwertern, sondern mit Challenges. Sprints, Quizfragen, Reaktion, Mut. Jedes Battle in der Stadt lädt ihn ein Stück auf."),
             systemImage: "trophy.fill"),
        Page(title: String(localized: "UND DU?"),
             text: String(localized: "Du hast den Blitz als Erster gesehen. Jetzt stehst du mitten in der Challengr-Liga. Fordere heraus, schalte die Kämpfer frei und lies ihre Geschichten."),
             systemImage: "figure.boxing")
    ]
}

extension GameCharacter {
    /// Titel des eigenen Kapitels in der Rahmengeschichte.
    var chapterTitle: String {
        switch self {
        case .junge:      return String(localized: "Der Erste am Fenster")
        case .maedchen:   return String(localized: "Die mit dem Notizbuch")
        case .sirBrecht:  return String(localized: "Der Ritter ohne Burg")
        case .ragnar:     return String(localized: "Der Lauteste aus dem Norden")
        case .hayato:     return String(localized: "Der Weg des Konters")
        case .kage:       return String(localized: "Schatten ohne Auftrag")
        case .kai:        return String(localized: "Das Gesicht der Liga")
        case .merlo:      return String(localized: "Der die Risse liest")
        case .lyra:       return String(localized: "Die Spurenleserin")
        case .kaeptnRex:  return String(localized: "Der Schatz im Blitz")
        case .crashDummy: return String(localized: "Testobjekt Nr. 1")
        case .frost:      return String(localized: "Mit dem ersten Schnee")
        case .sirBrechtBlitz: return String(localized: "Der Blitzgeborene")
        case .kaeptnRexJaeger: return String(localized: "Der Jäger der Könige")
        case .glitch:     return String(localized: "Fehler im System")
        }
    }

    /// Steckbrief und Kapitel in einem: woher die Figur kommt und was sie will.
    var story: String {
        switch self {
        case .junge:
            return String(localized: "Er hat den Blitz einschlagen sehen, mit dem Handy in der Hand. Am nächsten Morgen war da diese App. Wer sie geschickt hat, weiß er nicht – aber er hat sofort auf „Herausfordern“ gedrückt.")
        case .maedchen:
            return String(localized: "Sie war vor allen anderen beim Einschlag und hat als Einzige ein Foto vom ersten Riss. Seitdem schreibt sie auf, wer aus welchem Riss kommt. Überholen lässt sie sich von niemandem – am wenigsten vom Jungen von gegenüber.")
        case .sirBrecht:
            return String(localized: "Er kam durch den ersten Riss, mitten aus einem Turnier. Er suchte seine Burg und fand einen Supermarkt. Seitdem steht fest: Wenn es hier Turniere gibt, gewinnt er sie – mit Ehre und einem einzigen sauberen Hieb.")
        case .ragnar:
            return String(localized: "Sein Langschiff fuhr in einen Sturm, und plötzlich stand er auf einem Parkplatz. Für ihn ist die Stadt ein neues Land, das erobert werden muss – Battle für Battle. Seit Sir Brecht ihn einmal besiegt hat, will er nur noch eins: Revanche.")
        case .hayato:
            return String(localized: "Er meditierte unter einem Kirschbaum, als der Riss ihn holte. Hayato greift nie zuerst an. Er wartet, beobachtet – und kontert im perfekten Moment. Dass ihm ein Ninja durch den Riss gefolgt ist, macht ihn unruhig.")
        case .kage:
            return String(localized: "Niemand hat Kage durch einen Riss kommen sehen. Er war einfach plötzlich da. Man sagt, er sei Hayato gefolgt, um ein altes Duell zu beenden. Kage sagt dazu nichts. Kage sagt nie etwas.")
        case .kai:
            return String(localized: "Kai hat in der Stadt schon gekämpft, bevor der Blitz kam – bei Straßenturnieren, mit Bandana und viel zu viel Selbstvertrauen. Als die Kämpfer aus den Rissen auftauchten, sagte er als Erster: „Dann eben eine Liga.“ Nur Lyra ist auf der Laufstrecke schneller. Noch.")
        case .merlo:
            return String(localized: "Merlo ist nicht hineingestolpert – er hat den Riss mit Absicht geöffnet, um den Blitz zu erforschen. Er weiß mehr darüber als alle anderen, verrät es aber nur in Quizfragen. Dass Käpt'n Rex ihm das Zauberbuch abschwatzen will, findet er gar nicht lustig.")
        case .lyra:
            return String(localized: "Lyra kommt aus einem Wald, der nie aufhörte. Jetzt läuft sie durch Parks und Gassen und kennt jeden Check-in-Spot der Stadt. Kai behauptet, er sei schneller. Lyra lacht nur und läuft los.")
        case .kaeptnRex:
            return String(localized: "Käpt'n Rex glaubt, der Blitz ist ein Schatz – und Schätze gehören Piraten. Sein Schiff hängt irgendwo zwischen zwei Rissen fest, nur der Papagei ist mitgekommen. Rex gewinnt selten fair, aber immer mit Stil. Merlo traut ihm keinen Meter.")
        case .crashDummy:
            return String(localized: "Der Crash-Test-Dummy stand im Labor genau unter dem Einschlag. Seitdem kann er sich bewegen und will alles ausprobieren. Er war der erste Tester der Liga und ist heute Trainingspartner für alle, die üben wollen. Er verliert gern. Meistens.")
        case .frost:
            return String(localized: "Frost kam mit dem Winter, durch einen eisigen Riss oben am Berg, das Board unterm Arm. Wo sie fährt, gefriert der Boden. Die Liga ist ihr zu langsam – und das will sie ändern.")
        case .sirBrechtBlitz:
            return String(localized: "Man erzählt sich, Sir Brecht sei einmal ganz oben in der Liga angekommen – und der Blitz sei direkt in sein Schwert gefahren. Seitdem glüht seine Rüstung schwarz und gold, und über seinem Helm schwebt eine Krone aus Licht. Nur wer selbst den Rang Challengr erreicht, bekommt ihn je zu sehen.")
        case .kaeptnRexJaeger:
            return String(localized: "Irgendwann hat Käpt'n Rex aufgehört, Schätze zu jagen – und angefangen, Könige zu jagen. Mit Halstuch, Raben und einer Klinge, die rot glüht, holt er sich jedes Kopfgeld der Stadt. Wer ihn so sieht, weiß: Fünf Könige sind schon gefallen.")
        case .glitch:
            return String(localized: "Der Blitz hat nicht nur Risse in die Stadt geschlagen – einer ging mitten durch den Trainings-Dummy. Wer oft genug absichtlich gegen ihn verliert, bringt den Riss zum Flackern. Und dann bricht etwas heraus, das eigentlich gar nicht existieren dürfte.")
        }
    }

    /// Lieblingsspruch für den Steckbrief.
    var motto: String {
        switch self {
        case .junge:      return String(localized: "Wer zuerst drückt, gewinnt.")
        case .maedchen:   return String(localized: "Steht schon in meinem Buch.")
        case .sirBrecht:  return String(localized: "Ein Hieb genügt.")
        case .ragnar:     return String(localized: "LAUTER!")
        case .hayato:     return String(localized: "Geduld schlägt Eile.")
        case .kage:       return "…"
        case .kai:        return String(localized: "Dann eben eine Liga.")
        case .merlo:      return String(localized: "Wissen ist die stärkste Magie.")
        case .lyra:       return String(localized: "Versuch mitzuhalten.")
        case .kaeptnRex:  return String(localized: "Glück? Nein. Stil!")
        case .crashDummy: return String(localized: "Aua. Nochmal!")
        case .frost:      return String(localized: "Cool bleiben.")
        case .sirBrechtBlitz: return String(localized: "Ein Hieb. Ein Blitz. Aus.")
        case .kaeptnRexJaeger: return String(localized: "Jeder König fällt.")
        case .glitch:     return "F̷e̷h̷l̷e̷r̷ ̷4̷0̷4̷"
        }
    }

    /// Erzrivale – trifft man im Battle aufeinander, wird es ein Rivalen-Duell.
    var rival: GameCharacter? {
        switch self {
        case .junge:      return .maedchen
        case .maedchen:   return .junge
        case .sirBrecht:  return .ragnar
        case .ragnar:     return .sirBrecht
        case .hayato:     return .kage
        case .kage:       return .hayato
        case .merlo:      return .kaeptnRex
        case .kaeptnRex:  return .merlo
        case .kai:        return .lyra
        case .lyra:       return .kai
        case .crashDummy, .frost, .sirBrechtBlitz, .kaeptnRexJaeger, .glitch: return nil
        }
    }

    /// Was die Figur nach einem Sieg zum Verlierer sagt.
    var victoryLines: [String] {
        switch self {
        case .junge:      return [String(localized: "Nicht schlecht – aber ich war schneller."), String(localized: "Revanche? Jederzeit!")]
        case .maedchen:   return [String(localized: "Notiert: ein Sieg mehr für mich."), String(localized: "Das kommt in mein Buch.")]
        case .sirBrecht:  return [String(localized: "Ein Hieb. Mehr braucht es nicht."), String(localized: "Du hast mit Ehre verloren.")]
        case .ragnar:     return [String(localized: "HAHA! Noch eine Runde für Ragnar!"), String(localized: "Lauter jubeln als ich kann keiner!")]
        case .hayato:     return [String(localized: "Geduld schlägt Eile."), String(localized: "Du hast zuerst angegriffen. Fehler.")]
        case .kage:       return ["…", String(localized: "Du hast mich nicht kommen sehen.")]
        case .kai:        return [String(localized: "Willkommen in der Liga!"), String(localized: "Das war erst das Aufwärmen.")]
        case .merlo:      return [String(localized: "Das stand alles in meinem Buch."), String(localized: "Wissen ist die stärkste Magie.")]
        case .lyra:       return [String(localized: "Deine Spur hab ich schon von Weitem gesehen."), String(localized: "Versuch mal mitzuhalten!")]
        case .kaeptnRex:  return [String(localized: "Arrr! Die Trophäen nehm ich mit."), String(localized: "Glück? Nein. Stil!")]
        case .crashDummy: return [String(localized: "Aua. Aber gewonnen!"), String(localized: "Test bestanden.")]
        case .frost:      return [String(localized: "Zu langsam – eingefroren!"), String(localized: "Cool bleiben. Hab ich.")]
        case .sirBrechtBlitz: return [String(localized: "Ein Hieb. Ein Blitz. Aus."), String(localized: "Der Blitz hat entschieden.")]
        case .kaeptnRexJaeger: return [String(localized: "Dein Kopfgeld gehört jetzt mir."), String(localized: "Jeder König fällt.")]
        case .glitch:     return ["D̷u̷ ̷h̷a̷s̷t̷ ̷v̷e̷r̷l̷o̷r̷e̷n̷.", String(localized: "Fehler: Gegner nicht gefunden.")]
        }
    }

    /// Skins zählen wie ihre Figur (Blitzritter gegen Ragnar ist auch ein Rivalen-Duell).
    func isRival(of other: GameCharacter?) -> Bool { other != nil && base.rival == other?.base }
}

extension BattleResultData {
    /// Figuren von Sieger und Verlierer (nur mit Backend-Daten, sonst nil).
    var winnerCharacter: GameCharacter? {
        guard let p = participants, let id = winnerId else { return nil }
        return id == p.fromId ? p.fromCharacter : id == p.toId ? p.toCharacter : nil
    }

    var loserCharacter: GameCharacter? {
        guard let p = participants, let id = loserId else { return nil }
        return id == p.fromId ? p.fromCharacter : id == p.toId ? p.toCharacter : nil
    }

    /// Haben sich zwei Erzrivalen gegenübergestanden?
    var isRivalDuel: Bool {
        guard let p = participants, let from = p.fromCharacter else { return false }
        return from.isRival(of: p.toCharacter)
    }

    /// Spruch im Niederlage-Screen: statt des allgemeinen „GG!“ spricht die Sieger-Figur.
    /// Für dasselbe Battle immer derselbe Spruch.
    var victoryQuote: (speaker: GameCharacter, text: String)? {
        // Über dem Tageslimit schickt der Server einen Hinweis statt "GG!" – der steht schon unter den Trophäen
        guard trashTalk == "GG!" || (isUnrated && outcome == "WIN"), let winner = winnerCharacter else { return nil }
        let lines = winner.victoryLines
        let pick = Int((battleId ?? 0) % Int64(lines.count))
        return (winner, lines[pick])
    }
}
