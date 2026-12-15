"""Örnek cümleler için kısa Türkçe dilbilgisi notu üretir (build_words.py kullanır).

Kurallar cümlede gerçekten görülen yapıyı arar ve notta o parçayı tırnak içinde gösterir.
En çok iki not verilir; YDS'de sık sorulan yapılar önce gelir.
data/grammar_overrides.txt (id|not) kuralların önüne geçer.
"""
import re

PP_IRR = ("born|broken|brought|built|bought|caught|chosen|cut|dealt|done|drawn|driven|eaten|fed|felt|fought|found|forbidden|forgotten|frozen|given|"
          "grown|held|heard|hidden|hit|hurt|kept|known|laid|led|left|lost|made|meant|met|paid|put|read|run|said|seen|sent|set|shot|shown|"
          "sold|spent|split|spoken|spread|stolen|struck|stung|swept|taken|taught|thought|thrown|told|torn|understood|withdrawn|won|worn|wound|woven|written")
ADJ_ED = set("interested tired worried bored excited married aged crowded united divided limited detailed advanced experienced skilled gifted "
             "frightened annoyed surprised ashamed accustomed addicted opposed red hundred kindred sacred naked wicked indeed used "
             "concerned prepared pleased satisfied confused embarrassed dedicated committed determined talented complicated sophisticated "
             "untreated unanswered unexpected civilised isolated fashioned sized polished untouched endangered prolonged emancipated privileged overcrowded packed entitled devoted unprecedented retired".split())
PP = r"(?:[a-z]+ed|" + PP_IRR + r")"
ADV = r"(?:\s+(?:not|also|never|always|often|usually|still|already|recently|soon|now|only|just|once|[a-z]+ly)){0,2}(?:\s+well)?"
BE_T = [
    (r"\b(?:has|have)" + ADV + r"\s+been" + ADV + r"\s+({pp})\b", "Edilgen yapı (Present Perfect Passive)"),
    (r"\bhad" + ADV + r"\s+been" + ADV + r"\s+({pp})\b", "Edilgen yapı (Past Perfect Passive)"),
    (r"\b(?:is|are)" + ADV + r"\s+being" + ADV + r"\s+({pp})\b", "Edilgen yapı (Present Continuous Passive)"),
    (r"\b(?:was|were)" + ADV + r"\s+being" + ADV + r"\s+({pp})\b", "Edilgen yapı (Past Continuous Passive)"),
    (r"\b(?:has|have) been (used)\b", "Edilgen yapı (Present Perfect Passive)"),
    (r"\b(?:is|are) being (used)\b", "Edilgen yapı (Present Continuous Passive)"),
    (r"\b(?:is|are|was|were) (used) (?:to treat|for)\b", "Edilgen yapı (passive)"),
    (r"\b(?:can|could|may|might|must|should|will|would|cannot)" + ADV + r"\s+be" + ADV + r"\s+({pp})\b", "Kipli edilgen yapı (modal + be + V3)"),
    (r"\b(?:was|were)" + ADV + r"\s+({pp})\b", "Edilgen yapı (Simple Past Passive)"),
    (r"\b(?:is|are)" + ADV + r"\s+({pp})\b", "Edilgen yapı (Simple Present Passive)"),
]

# (desen, not)  -- sıra önceliktir
CONNECT = [
    (r"^under no circumstances?\b", "Devrik yapı: olumsuz ifade 'Under no circumstance(s)' başa gelince yardımcı fiil özneden önce gelir"),
    (r"^(?:never|rarely|seldom|little) (?:do|does|did|have|has|had|is|are|was|were|can|will)\b", "Devrik yapı: '{0}' başa gelince yardımcı fiil özneden önce gelir (inversion)"),
    (r"^(?:scarcely|hardly|barely) had\b.*\bwhen\b", "Devrik yapı: 'Scarcely/Hardly had + özne + V3 ... when' = '... -mıştı ki'"),
    (r"^no sooner had\b", "Devrik yapı: 'No sooner had ... than' = '-er -mez'"),
    (r"^not only\b", "Devrik yapı: 'Not only' başa gelince yardımcı fiil özneden önce gelir"),
    (r"\bunless\b", "Koşul bağlacı: 'unless' = 'if not' (-medikçe); kendi cümlesinde fiil olumlu kalır"),
    (r"\bprovided that\b", "Koşul bağlacı: 'provided that' (-mesi şartıyla) = 'as long as / only if'"),
    (r"\bas long as\b", "Koşul bağlacı: 'as long as' (-dığı sürece) = 'provided that'"),
    (r"\bin case\b(?! of)", "Önlem bildiren bağlaç: 'in case' (-ebilir diye, ihtimaline karşı) + cümle"),
    (r"\bin case of\b", "'in case of' (-mesi durumunda) edat öbeğidir; ardından isim gelir"),
    (r"\blest\b", "Amaç-önlem bağlacı: 'lest' (-mesin diye) anlamca olumsuzdur; ardından 'should' ya da yalın fiil gelir"),
    (r"\beven if\b", "Zıtlık-koşul bağlacı: 'even if' (-se bile) + cümle"),
    (r"\balthough\b", "Zıtlık bağlacı: 'although' (-e rağmen) + cümle = 'even though'; isimle 'despite' kullanılır"),
    (r"\beven though\b", "Zıtlık bağlacı: 'even though' (-e rağmen) + cümle = 'although'"),
    (r"\bin spite of\b", "Zıtlık edatı: 'in spite of' + isim/Ving = 'despite'; cümleyle 'although' kullanılır"),
    (r"\bdespite\b", "Zıtlık edatı: 'despite' + isim/Ving = 'in spite of'; cümleyle 'although' kullanılır"),
    (r"\bnotwithstanding\b", "Zıtlık edatı: 'notwithstanding' + isim = 'despite / in spite of'"),
    (r"\balbeit\b", "Zıtlık bağlacı: 'albeit' tam cümle değil, sıfat/zarf alır (albeit slowly = yavaş da olsa)"),
    (r"\bwhereas\b", "Karşıtlık bağlacı: 'whereas' (oysa, -iken) iki durumu karşılaştırır = 'while'"),
    (r"^while (?:some|many|most|the)\b.*,", "Karşıtlık bağlacı: 'while' burada zaman değil zıtlık bildirir (-iken, oysa) = 'whereas'"),
    (r"\bnow that\b", "Neden bağlacı: 'now that' (-dığına göre, madem) + cümle = 'since'"),
    (r"\bgiven that\b", "'given that' (-dığı göz önüne alındığında) + cümle = 'considering that'"),
    (r"\binsofar as\b", "Derece bağlacı: 'insofar as' (-dığı ölçüde) + cümle"),
    (r"\bin that\b(?= (?:both|it|they|he|she|the)\b)", "'in that' (-mesi bakımından) + cümle; benzerliğin/farkın yönünü açıklar"),
    (r"\bso that\b", "Amaç bağlacı: 'so that' (-sın diye) + cümle; genellikle can/could/will/would ile kullanılır"),
    (r"\bbecause of\b", "Neden edatı: 'because of' + isim = 'due to / owing to'; cümleyle 'because' kullanılır"),
    (r"\bowing to\b", "Neden edatı: 'owing to' + isim = 'because of / due to'"),
    (r"\bon account of\b", "Neden edatı: 'on account of' + isim = 'because of'"),
    (r"\bdue to\b", "Neden edatı: 'due to' + isim = 'because of / owing to'"),
    (r"\bthanks to\b", "Neden edatı: 'thanks to' (sayesinde) + isim; olumlu sonuçlarda kullanılır"),
    (r"\bin order to\b", "Amaç bildiren mastar: 'in order to' + yalın fiil (-mek için) = 'so as to'"),
    (r"; (however|nevertheless|nonetheless),", "Zıtlık geçiş ifadesi: '{1}' iki bağımsız cümleyi bağlar; öncesinde ';' sonrasında ',' gelir"),
    (r"; (therefore|thus|hence|accordingly),", "Sonuç geçiş ifadesi: '{1}' (bu nedenle) iki bağımsız cümleyi bağlar; öncesinde ';' sonrasında ',' gelir"),
    (r"; (moreover|furthermore|besides),", "Ekleme geçiş ifadesi: '{1}' (üstelik) iki bağımsız cümleyi bağlar"),
    (r"; (otherwise),", "Koşul geçiş ifadesi: 'otherwise' (aksi hâlde) = 'if not'"),
    (r"; (by contrast|conversely|on the contrary),", "Karşıtlık geçiş ifadesi: '{1}' iki bağımsız cümleyi karşılaştırır"),
    (r"; (similarly|likewise),", "Benzerlik geçiş ifadesi: '{1}' (benzer şekilde) iki bağımsız cümleyi bağlar"),
    (r"; (meanwhile|alternatively),", "Geçiş ifadesi: '{1}' iki bağımsız cümleyi bağlar; öncesinde ';' sonrasında ',' gelir"),
    (r"\bthereby ([a-z]+ing)\b", "Sonuç bildiren ortaç: 'thereby + Ving' (böylece -erek)"),
    (r"^in addition to\b", "Ekleme edatı: 'in addition to' + isim/Ving = 'besides / as well as'"),
    (r"^besides ([a-z]+ing)\b", "Ekleme edatı: 'besides' + isim/Ving (-in yanı sıra) = 'in addition to'"),
    (r"\bas well as\b", "Ekleme yapısı: 'as well as' (-in yanı sıra) benzer ögeleri bağlar"),
    (r"\binstead of\b", "'instead of' (-in yerine) + isim/Ving"),
    (r"\bas opposed to\b", "Karşıtlık edatı: 'as opposed to' (-in aksine) + isim/Ving"),
    (r"\bin contrast to\b", "Karşıtlık edatı: 'in contrast to' (-in aksine) + isim = 'unlike'"),
    (r"\bcontrary to\b", "Karşıtlık edatı: 'contrary to' (-in aksine) + isim"),
    (r"\brather than\b", "Tercih yapısı: 'rather than' (-mek yerine, -den ziyade)"),
    (r"\bregardless of\b", "'regardless of' (-e bakılmaksızın) + isim"),
    (r"\bso (?:[a-z]+ )?([a-z]+) that\b", "Neden-sonuç yapısı: 'so + sıfat/zarf + that' (o kadar ... ki)"),
    (r"\bso (?:many|much|few|little) [a-z ]+?that\b", "Neden-sonuç yapısı: 'so many/much/little ... that' (o kadar ... ki)"),
    (r"\bsuch (?:an? )?[a-z ]+? that\b", "Neden-sonuç yapısı: 'such + isim öbeği + that' (öyle ... ki)"),
    (r"\btoo ([a-z]+) (?:for [a-z ]+? )?to [a-z]+\b", "'too + sıfat + to V' (-emeyecek kadar ...): anlamca olumsuzdur"),
    (r"\b([a-z]+) enough to [a-z]+\b", "'sıfat + enough + to V' (-ecek kadar ...)"),
    (r"\benough [a-z]+ to [a-z]+\b", "'enough + isim + to V' (-ecek kadar ...)"),
    (r"\bnot only\b.*\bbut\b", "İkili bağlaç: 'not only ... but also' (yalnızca ... değil, aynı zamanda)"),
    (r"\bboth\b[^.,;]*\band\b", "İkili bağlaç: 'both ... and' (hem ... hem de) aynı türden iki ögeyi bağlar"),
    (r"\beither\b[^.;]*\bor\b", "İkili bağlaç: 'either ... or' (ya ... ya da)"),
    (r"\bneither\b[^.;]*\bnor\b", "İkili bağlaç: 'neither ... nor' (ne ... ne de); fiil olumlu kalır"),
    (r"\bthe (?:more|[a-z]+er)\b[^.]*, the (?:more|[a-z]+er)\b", "Paralel karşılaştırma: 'the + comparative ..., the + comparative' (ne kadar ... o kadar)"),
    (r"\bit (?:is|was) (imperative|essential|vital|important|necessary|crucial) that\b", "İstek kipi (subjunctive): 'It is {1} that + özne + yalın fiil'"),
    (r"\b(ordered|demand|demanded|insist|insisted|suggest|suggested|recommend|recommended|propose|proposed|require|required|request|requested) that\b[^.]* (?:should )?(?:be|resign)\b", "'{1} that + özne + (should) + yalın fiil' (subjunctive)"),
    (r"\b(must|may|might|could|should|would) have (" + PP_IRR + r"|[a-z]+ed|been)\b", "Geçmişe yönelik kip: '{0}' (modal + have + V3)"),
    (r"\bmore and more\b|\b([a-z]+er) and \1\b", "Artan karşılaştırma: '{0}' (gittikçe daha ...)"),
    (r"\bas (?!well|soon|long|far)([a-z]+) as\b", "Eşitlik karşılaştırması: 'as + sıfat/zarf + as' (... kadar)"),
    (r"\bwhether\b.*\b(?:or not|or)\b|\bwhether\b", "İsim cümleciği: 'whether' (-ip -mediği) + cümle"),
]


def cond(s):
    m = re.search(r"\bif\b(.*)", s)
    if not m:
        return None
    low = s
    if re.search(r"\b(?:check|checks|ask|asked|know|see|wonder) (?:whether|if)\b", low):
        return None
    if re.search(r"\bif\b[^.]*\bhad [a-z]+", low) and re.search(r"\bwould have\b|\bcould have\b|\bmight have\b", low):
        return "Koşul cümlesi (Type 3): 'if + had V3, would have V3'; geçmişte gerçekleşmemiş durum"
    if re.search(r"\b(?:would|could|might)\b(?! have)", low) and not re.search(r"\b(?:will|can|may|must|should)\b", low) and not re.search(r"\bif\b[^,]*\b(?:is|are|has|have|does|do)\b", low):
        return "Koşul cümlesi (Type 2): 'if + V2, would/could + V1'; şimdiki ya da varsayımsal, gerçek dışı durum"
    if re.search(r"\bif [a-z ]*?should [a-z]+", low):
        return "Koşul cümlesi: 'if + özne + should' küçük bir olasılık bildirir (-ecek olursa)"
    if re.search(r"\bwill\b|\bcould\b|\bmay\b|\bcan\b|\bmust\b|\bshould\b|\bcannot\b", low):
        return "Koşul cümlesi (Type 1): 'if + Simple Present, will/can/may/must + V1'; gerçekleşmesi olası durum"
    if re.match(r"^if\b[^,]*, [a-z]+ ", low) and not re.search(r", (?:the|it|they|he|she|we|you|a|an|his|her|their|many|most|some)\b", low):
        return "Koşul cümlesi: 'if + Simple Present' + emir cümlesi (-irse ...)"
    return "Koşul cümleciği: 'if' (-se/-sa) ile bağlanmış yan cümle"


def passive(s):
    for pat, name in BE_T:
        for m in re.finditer(pat.replace("{pp}", PP), s):
            if (m.group(1) in ADJ_ED and m.group(1) != "used") or (m.group(1) == "left" and "were" not in m.group(0) and "was" not in m.group(0)):
                continue
            by = re.match(r"[^.,;]{0,25}?\bby (?!(?:the end|the time|[a-z]+ing|bus|train|hand|20|friday|\d)\b)(?:the |a |an |his |her |their )?[a-z]+", s[m.end():])
            return f"{name}: '{m.group(0)}'" + ("; işi yapan 'by' ile verilmiş" if by else "")
    return None


NOUNS_BEFORE = r"(?:[a-z]+(?:s|er|or|ist|ion|ment|man|men|ty|ness|e|t|d|n|k|y|m|h|g|l|p|r|c|w)|people|children|one|those)"


def relative(s):
    m = re.search(r"\b(of|in|to|with|for|from|at|on|by) which\b", s)
    if m:
        return f"Edatlı sıfat cümleciği: '{m.group(0)}' önceki ismi niteler"
    m = re.search(r"\bwhose ([a-z]+)\b", s)
    if m:
        return f"Sıfat cümleciği (relative clause): 'whose {m.group(1)}' iyelik bildirir (ki onun)"
    m = re.search(r"\b(?:whom)\b", s)
    if m:
        return "Sıfat cümleciği (relative clause): 'whom' kişiyi niteler ve cümlecikte nesnedir"
    m = re.search(r", (which|who) ([a-z]+)", s)
    if m:
        return f"Virgüllü sıfat cümleciği (non-defining): ', {m.group(1)}' ek bilgi verir; burada 'that' kullanılamaz"
    m = re.search(r"\b([a-z]+) (who) ([a-z]+)", s)
    if m and m.group(1) not in ("know", "asked", "ask", "of", "letters"):
        return f"Sıfat cümleciği (relative clause): 'who {m.group(3)} ...' '{m.group(1)}' sözcüğünü niteler (-en/-an)"
    m = re.search(r"\b([a-z]+) (which) ([a-z]+)", s)
    if m and m.group(1) in ("areas", "area", "way", "process", "system", "theory", "idea", "disease", "book", "law", "period"):
        return f"Sıfat cümleciği (relative clause): 'which {m.group(3)} ...' '{m.group(1)}' sözcüğünü niteler"
    return None


THAT_VERBS = ("show|shows|showed|shown|suggest|suggests|suggested|believe|believes|believed|claim|claims|claimed|argue|argues|argued|prove|proves|proved|indicate|indicates|indicated|"
              "demonstrate|demonstrates|demonstrated|conclude|concludes|concluded|assume|assumes|assumed|admit|admits|admitted|deny|denies|denied|reveal|reveals|revealed|announced|confirm|confirmed|"
              "ruled|rule|wager|say|says|said|think|thinks|thought|warn|warns|warned|estimate|estimates|estimated|discovered|realise|realised|feel|feels|felt|know|knows|knew|found|hope|hopes|predict|predicts|insist|insists|"
              "contend|allege|imply|implies|ensure|ensures|fear|fears|stipulate|stipulates|concede|presume|hypothesize|deduce|learned|learnt|point out|noticed|promised|agree|agreed|mean|means|told|told him|told them|report|reported|states|stated|acknowledge|acknowledged|hypothesise|complained|explained|declared|believed|worry|worries|recognise|doubted|doubt|signify|convinced|assured|assure")


def that_clause(s):
    m = re.search(r"\bit (?:is|was|seems|appears)(?: [a-z]+)? ([a-z]+) that\b", s)
    if m:
        return f"'It is + sıfat/isim + that' yapısı: asıl özne '{m.group(1)} that ...' ile başlayan isim cümleciğidir"
    m = re.search(r"\b(" + THAT_VERBS + r") that\b", s)
    if m:
        return f"İsim cümleciği (noun clause): '{m.group(1)} that ...' fiilin nesnesidir (-dığını/-eceğini)"
    m = re.search(r"\b(assurance|guarantee|realisation|wager|fact|idea|belief|claim|claims|evidence|proof|notion|assumption|view|news|indication|conclusion|theory|fallacy|warning|possibility|delusion|hope|fear|confident|doubt|adamant|aware|certain|sure) that\b", s)
    if m:
        return f"'{m.group(1)} that ...' yapısı: 'that' ile başlayan cümlecik '{m.group(1)}' sözcüğünün içeriğini açıklar"
    m = re.search(r"\b([a-z]+) that (is|are|was|were|has|have|had|can|could|will|may|do|does|did|cannot|[a-z]+s|[a-z]+ed|[a-z]+)\b", s)
    if m and m.group(1) not in ("so", "such", "now", "given", "provided", "in", "at", "after", "before", "of", "on", "for", "with", "to", "from", "and", "by", "is", "was"):
        return f"Sıfat cümleciği (relative clause): 'that {m.group(2)} ...' '{m.group(1)}' sözcüğünü niteler"
    return None


NOT_ING = set("thing something nothing everything anything king ring spring string building morning evening during according being "
              "ceiling wedding meeting feeling interesting sling wing living working training painting finding warning hearing rising growing existing "
              "leading missing surprising misleading challenging thrilling appalling staggering promising overwhelming lasting polluting following".split())
PREP_ING = r"\b(of|for|by|without|from|in|after|before|about|at|on|with|against|when|while|than|despite|besides|through) ([a-z]+ing)\b"


def verbals(s):
    m = re.search(r", ([a-z]+ing)\b(?! (?:is|are))", s)
    if m and m.group(1) not in NOT_ING:
        return f"Ortaç öbeği (participle clause): ', {m.group(1)} ...' ana cümledeki işin sonucunu ya da eş zamanlı bir durumu bildirir"
    m = re.search(r"\bby ([a-z]+ing)\b", s)
    if m and m.group(1) not in NOT_ING:
        return f"Yöntem bildiren yapı: 'by {m.group(1)}' (-erek/-arak)"
    m = re.search(r"\b(while|when) ([a-z]+ing)\b", s)
    if m and m.group(2) not in NOT_ING:
        return f"Kısaltılmış zaman cümleciği: '{m.group(0)}' (-erken); özne ana cümleyle aynıdır"
    m = re.search(r"\b(prevent|prevents|prevented|stop|stopped|discourage|discourages|keep|deter|deters)\b [a-z' ]+? from ([a-z]+ing)\b", s)
    if m:
        return f"'{m.group(1)} + nesne + from + Ving' (birinin/bir şeyin -mesini engellemek)"
    m = re.search(r"\b(expect|expects|expected|encourage|encourages|encouraged|allow|allows|allowed|enable|enables|enabled|force|forced|persuade|persuaded|ask|asked|advise|advises|advised|tell|told|require|requires|urge|urged|"
                  r"help|helps|helped|order|ordered|teach|cause|causes|caused|want|wants|compel|warn|warned|convince|convinced|invite|invited|lead|leads|exhort) ((?:the |a |an |his |her |their |its )?[a-z']+(?: [a-z']+){0,3}?) (not )?to ([a-z]+)\b", s)
    if m and not re.search(r"\b(?:is|are|was|were|be|been) " + m.group(1), s) and m.group(2) not in ("him", "in", "by") and not re.search(r"damage|embarrassment|harm|injury|\bthat\b", m.group(2)) and not re.search(r"\b(of|in|on|for|and|with|by|than)\b", m.group(2)):
        return f"'{m.group(1)} + nesne + to V' kalıbı: '{m.group(0)}'"
    m = re.search(PREP_ING, s)
    if m and m.group(2) not in NOT_ING and not re.search(r"\b(?:in cleaning products|in shopping|of teaching|in developing|for shopping|on growing|than developing)\b", s):
        return f"Edattan sonra isim-fiil (gerund): '{m.group(0)}'; edatların ardından fiil '-ing' alır"
    return None


def it_to(s):
    m = re.search(r"\bit (?:is|was|would be|can be|may be|becomes|is becoming|is often|will be)(?: [a-z]+ly| very| more| also| still| not| too| becoming| hard)? ?([a-z]+)(?: for [a-z ]+?)? to ([a-z]+)\b", s)
    if m and m.group(1) not in ("expected", "said", "able", "likely", "used", "going"):
        return f"'It is + sıfat/isim + to V' yapısı: 'it' biçimsel öznedir, asıl özne 'to {m.group(2)} ...' öbeğidir"
    m = re.search(r"\b(?:find|finds|found|makes|make|made) it ([a-z]+)(?: for [a-z ]+?)? to ([a-z]+)\b", s)
    if m:
        return f"'find/make + it + sıfat + to V' yapısı: 'it' biçimsel nesnedir, asıl nesne 'to {m.group(2)} ...' öbeğidir"
    m = re.search(r"\bit (?:takes|took|will take|may take) [a-z ]+? to ([a-z]+)\b", s)
    if m:
        return f"Süre kalıbı: 'It takes + (kişi) + süre + to V' (-mesi ... sürer)"
    return None


def compar(s):
    m = re.search(r"\b(?:the )?(most|least) ([a-z]+)\b(?= [a-z]+)", s)
    if re.search(r"\bthe most [a-z]+\b|\b(?:his|her|its|their) most [a-z]+\b", s):
        m = re.search(r"\b(?:the|his|her|its|their) (?:[a-z]+ )?most [a-z]+\b", s)
        if m:
            return f"En üstünlük derecesi (superlative): '{m.group(0)}'"
    m = re.search(r"\bthe (?:second |world's )?((?!forest|rest|west|harvest|interest|guest|test|priest|conquest|protest|best of|honest|latest)[a-z]+est)\b", s)
    if m:
        return f"En üstünlük derecesi (superlative): '{m.group(0)}'"
    m = re.search(r"\b(far |much |even |significantly |slightly )?(more|less|fewer) ([a-z]+)(?: [a-z]+){0,4}? than\b", s)
    if m:
        return f"Karşılaştırma (comparative): '{(m.group(1) or '')}{m.group(2)} ... than'"
    m = next((x for x in re.finditer(r"\b([a-z]+)(?= [^.;]*?\bthan\b)", s) if x.group(1) in COMP), None)
    if m:
        return f"Karşılaştırma (comparative): '{m.group(1)} ... than' (-den daha ...)"
    return None


def wh_clause(s):
    m = re.search(r"\b(know|knows|understand|understands|understood|explain|explains|show|shows|determine|determines|realize|see|decide|decided|discover|learn|learns|wonder|predict|specify|work out|find out|figure out|influence|affect|about|on|unclear|of|comprehend|dictate|judge|estimate) (how|why|what|where|when|which)\b", s)
    if m:
        return f"İsim cümleciği (noun clause): '{m.group(2)} ...' '{m.group(1)}' sözcüğünün nesnesidir; soru değil düz cümle dizilişi kullanılır"
    return None


def time_clause(s):
    m = re.search(r"\b(as soon as|before|after|until|when|whenever|once|since|as|while|because|since)\b (?:the|it|they|he|she|we|you|a|an|this|these|most|some|many|his|her|their|all|people|no|there)\b", s)
    if not m:
        return None
    w = m.group(1)
    d = {"as soon as": "-er -mez", "before": "-meden önce", "after": "-dikten sonra", "until": "-inceye kadar", "when": "-dığında", "whenever": "ne zaman ... -se",
         "once": "-er -mez, -ince", "while": "-iken", "because": "-dığı için", "as": "-dikçe / -iken / -dığı için"}
    if w in ("before", "after", "until", "since", "as"):
        rest = s[m.end(1):].split(",")[0]
        if not re.search(r"\b(?:is|are|was|were|has|have|had|do|did|does|can|could|will|would|they|it|he|she|we|you)\b", rest):
            return None
        if w == "as" and not re.match(r"^as ", s) and not re.search(r"\bas (?:they|it|he|she|we|people)\b", s):
            return None
        if w == "since":
            return None
    kind = "Neden bağlacı" if w == "because" else "Zaman cümleciği"
    return f"{kind}: '{w}' ({d[w]}) + cümle"


def tense(s):
    m = re.search(r"\b(has|have) been (?:[a-z]+ly )?[a-z]+ing\b", s)
    if m:
        return f"Present Perfect Continuous: '{m.group(0)}'; geçmişte başlayıp süren eylem"
    m = re.search(r"\b(had)" + ADV + r" (" + PP + r"|been|become|gone|begun|come)\b", s)
    if m and m.group(2) not in ADJ_ED:
        return f"Past Perfect: '{m.group(0)}'; geçmişteki başka bir olaydan önce tamamlanan eylem"
    m = re.search(r"\b(has|have)" + ADV + r" (" + PP + r"|been|become|gone|begun|come|fallen|risen|run)\b", s)
    if m and m.group(2) not in ADJ_ED:
        ext = ""
        if re.search(r"\bsince\b", s):
            ext = "; 'since' başlangıç noktasını verir"
        elif re.search(r"\bfor (?:[a-z]+ )?(?:years|centuries|decades|months|weeks|days)\b", s):
            ext = "; 'for' süreyi verir"
        return f"Present Perfect: '{m.group(0)}'; geçmişte olup etkisi/ilgisi bugüne uzanan eylem{ext}"
    m = re.search(r"\bused to ([a-z]+)\b", s)
    if m and not re.search(r"\b(?:is|are|was|were|be|been|being) (?:[a-z]+ )?used to\b", s) and re.search(r"\b(?:farmers|factory|people|always|he|she|they|it|we) used to", s):
        return f"'used to + V1': artık sürmeyen geçmiş alışkanlık ('{m.group(0)}')"
    return None


def infinitive(s):
    m = re.search(r"\b(is|are|was|were|be) (expected|likely|believed|thought|said|known|able|willing|ready|designed|allowed|forced|required|asked|determined|unable|reluctant|prone|unlikely|eager|apt|supposed) to ([a-z]+)\b", s)
    if m:
        return f"'be {m.group(2)} to V' kalıbı: '{m.group(0)}'"
    m = re.search(r"\b(decided|decide|refused|refuse|agreed|agree|managed|manage|failed|fail|fails|tried|try|tries|trying|plan|plans|planned|hope|hopes|hoped|want|wants|wanted|aim|aims|promised|promise|threatened|offered|tend|tends|need|needs|"
                  r"attempt|attempts|attempted|continue|continues|continued|began|begin|begins|intend|seek|seeks|struggle|strive|afford|learn|learned|choose|chose|prefer|seem|seems|seemed|appear|appears|wish|wishes|expect|hesitate|prepared|wish|deserve|like|likes) to (?!the\b|a\b|an\b|his\b|her\b|its\b)([a-z]+)\b", s)
    if m and not re.search(r"\b(?:is|are|was|were|be|been|the|a|an|no|of) $", s[:m.start()]):
        return f"'{m.group(1)} + to V' kalıbı: bu fiilden sonra mastar gelir ('{m.group(0)}')"
    m = re.search(r"\b(had|have|has) to (?!the\b|a\b|an\b)([a-z]+)\b", s)
    if m:
        return f"Zorunluluk: '{m.group(0)}' (have to + V1, -mek zorunda olmak)"
    m = re.search(r"\b(right|ability|need|attempt|opportunity|time|way|chance|obligation|effort|efforts|decision|desire|plan|duty|tendency|power|permission|first|last|right|freedom) to ([a-z]+)\b", s)
    if m:
        return f"İsmi niteleyen mastar: '{m.group(0)}' (-me/-mek ...)"
    return None


INTRANS = set("escaped decided refused arrived died agreed failed lived worked remained disappeared happened occurred led left fought paid met looked ran said asked "
              "suffered protested voted waited walked apologised resigned argued rested complained responded reacted apologized participated travelled competed relied depended "
              "gathered continued returned moved turned fell rose stood sat broke began survived struggled cooperated collaborated commented insisted lasted".split())
COMP = set("""better worse bigger smaller larger higher lower faster slower stronger weaker longer shorter older younger cheaper harder easier safer healthier
deeper warmer colder hotter richer poorer stricter quicker taller newer wider brighter lighter heavier happier thinner clearer cleaner cooler darker earlier later sharper
steeper simpler fairer closer greater louder nearer louder""".split())


def reduced(s):
    m = re.search(r"\b([a-z]+s?) (" + PP + r") (by|in|from|at|with|on|for|of) ", s)
    if m and re.search(r"\b(?:the|a|an|of|some|many|most|these|all|his|her|their|[a-z]+al|[a-z]+ic) " + m.group(1) + r"\b", s[:m.end(1)]) \
            and m.group(2) not in ADJ_ED and m.group(2) not in INTRANS and re.search(r"\b(?:is|are|was|were|has|have|can|may|will)\b", s[m.end():]) \
            and not re.search(r"\b(?:is|are|was|were|be|been|has|have|had|not|and|that|who|which|it|he|she|they)$", m.group(1)):
        return f"Kısaltılmış sıfat cümleciği (reduced relative): '{m.group(1)} {m.group(2)} ...' = '{m.group(1)} which/who + be + {m.group(2)} ...'"
    return None


MODALS = [
    (r"\bmust not\b", "Kip: 'must not' yasak bildirir (-memeli)"),
    (r"\bmust\b", "Kip: 'must + V1' zorunluluk bildirir (-meli/-malı)"),
    (r"\bshould(?: not| never)?\b", "Kip: 'should + V1' tavsiye/beklenti bildirir (-meli/-malı)"),
    (r"\bcould(?: not)?\b", "Kip: 'could + V1' geçmişte yapabilme ya da olasılık bildirir (-ebildi / -ebilirdi)"),
    (r"\bmay(?: not)?\b|\bmight\b", "Kip: '{0} + V1' olasılık bildirir (-ebilir)"),
    (r"\bwould\b", "Kip: 'would + V1' varsayımsal durum bildirir (-erdi/-ecekti)"),
    (r"\bcannot\b|\bcan\b", "Kip: '{0} + V1' yapabilme/olanak bildirir"),
    (r"\bwill(?: not| never)?\b(?! to live)", "Simple Future: 'will + V1' gelecekle ilgili tahmin ya da karar bildirir (-ecek/-acak)"),
]
PAST_V = r"\b(?!(?:need|indeed|speed|feed|seed|breed|exceed|succeed|red|hundred|bed|embed|proceed|shed|spread|unprecedented)\b)([a-z]+ed|was|were|did|" + \
         r"became|began|bought|brought|built|came|caught|chose|drew|drove|fell|felt|fought|found|froze|gave|got|grew|held|kept|knew|led|left|lost|made|met|paid|ran|rose|said|sat|saw|sent|sold|spent|spoke|stole|stood|struck|swam|taught|threw|told|took|went|woke|won|wore|wrote|flew|broke|hit|cut|put|set)\b"


def past_ok(m, s):
    w = m.group(1)
    if w.endswith("ed") and re.search(r"\b(?:everything|ware|remain|remains|crop|medium-) ?$", s[:m.start()]):
        return False
    if s[m.start() - 1:m.start()] == "-":
        return False
    if w in ADJ_ED - {"used", "prepared", "confused", "surprised", "opposed", "committed", "divided", "satisfied", "pleased", "determined", "devoted"}:
        return False
    if w in ("left", "cut", "set", "hit", "put", "made") and re.match(r" (?:wing|side|into|of|up of)\b", s[m.end():]):
        return False
    if w.endswith("ed") and re.search(r"\b(?:the|a|an|of|very|with|many|few|more|most|its|his|her|their|for|in|from|as|by|between|some) (?:[a-z]+ly )?$", s[:m.start()]):
        return False
    return True


def base_tense(s, orig):
    if re.match(r"^(?:please|do not|don't|never|always|take|wash|cook|let|put|avoid|keep|check|store|turn|read|use) ", s):
        return "Emir cümlesi (imperative): özne söylenmez, fiil yalın hâldedir"
    if re.match(r"^(?:who|what|why|how|when|where|do|does|did|is|are|can) .*\?$", s):
        return "Soru cümlesi: yardımcı fiil ya da soru sözcüğü başta yer alır"
    m = re.search(r"\b(am|is|are) (?:not |still |now |slowly |gradually |currently |[a-z]+ly )?([a-z]+ing)\b", s)
    if m and m.group(2) not in ("interesting", "misleading", "promising", "appalling", "thrilling", "challenging", "surprising", "alarming"):
        return f"Present Continuous: '{m.group(0)}'; şu sıralarda süren eylem"
    m = re.search(r"\b(was|were) (?:not |still |[a-z]+ly )?([a-z]+ing)\b", s)
    if m and m.group(2) not in ("interesting", "misleading", "thrilling", "surprising"):
        return f"Past Continuous: '{m.group(0)}'; geçmişte süren eylem"
    m = re.search(r"\bthere (is|are|was|were)\b", s)
    if m:
        return f"'there {m.group(1)}' yapısı: bir şeyin varlığını/yokluğunu bildirir (var/yok); fiil ardından gelen isme uyar"
    for pat, t in MODALS:
        m = re.search(pat, s)
        if m:
            return t.replace("{0}", m.group(0))
    m = re.search(r"\b(?:does|do) not ([a-z]+)\b", s)
    if m:
        return f"Simple Present (olumsuz): '{m.group(0)}'; genel doğru ya da alışkanlık"
    m = re.search(r"\bdid not ([a-z]+)\b", s)
    if m:
        return f"Simple Past (olumsuz): '{m.group(0)}'"
    m = next((x for x in re.finditer(PAST_V, s) if past_ok(x, s)), None)
    pres = re.search(r"\b(?:is|are|has|have|does|do)\b", s)
    if m and not pres:
        return f"Simple Past: '{m.group(1)}'; geçmişte tamamlanmış eylem ya da durum"
    return "Simple Present: genel doğru, alışkanlık ya da kalıcı durum bildirir"


COLLOC = [
    (r"suffer(?:s|ed|ing)? from", "suffer from", "-den muzdarip olmak"), (r"depend(?:s|ed)? (?:[a-z]+ )?on", "depend on", "-e bağlı olmak"),
    (r"(?:lead|leads|led) to", "lead to", "-e yol açmak"), (r"result(?:s|ed)? in", "result in", "ile sonuçlanmak"), (r"rel(?:y|ies|ied) (?:solely )?on", "rely on", "-e güvenmek"),
    (r"consist(?:s|ed)? of", "consist of", "-den oluşmak"), (r"contribute(?:s|d)? to", "contribute to", "-e katkıda bulunmak"), (r"stem(?:s|med)? from", "stem from", "-den kaynaklanmak"),
    (r"derive(?:s|d)? from", "derive from", "-den türemek"), (r"cop(?:e|es|ed) with", "cope with", "ile başa çıkmak"), (r"deal(?:s)? with|dealt with", "deal with", "ile ilgilenmek"),
    (r"compl(?:y|ies|ied) with", "comply with", "-e uymak"), (r"adhere(?:s|d)? to", "adhere to", "-e bağlı kalmak"), (r"refer(?:s|red)? to", "refer to", "-e atıfta bulunmak"),
    (r"respond(?:s|ed)? to", "respond to", "-e yanıt vermek"), (r"object(?:s|ed)? to", "object to", "-e itiraz etmek"), (r"belong(?:s|ed)? to", "belong to", "-e ait olmak"),
    (r"focus(?:es|ed)? on", "focus on", "-e odaklanmak"), (r"account(?:s|ed)? for", "account for", "oluşturmak, açıklamak"), (r"replace(?:s|d)? [a-z ]+ with", "replace ... with", "... ile değiştirmek"),
    (r"accuse(?:s|d)? [a-z ]*of", "accuse ... of", "... ile suçlamak"), (r"protect(?:s|ed)? [a-z ]+ from", "protect ... from", "... -den korumak"), (r"vary|varies (?:from|according)", "vary from ... to", "-den -e değişmek"),
    (r"compete(?:s|d)? with", "compete with", "ile rekabet etmek"), (r"associate(?:s|d)? with", "associate with", "ile ilişkilendirmek"), (r"agree(?:s|d)? on", "agree on", "üzerinde anlaşmak"),
    (r"responsible for", "responsible for", "-den sorumlu"), (r"famous for", "famous for", "ile ünlü"), (r"aware of", "aware of", "-in farkında"), (r"capable of", "capable of", "-ebilen"),
    (r"similar to", "similar to", "-e benzer"), (r"different from", "different from", "-den farklı"), (r"dependent on", "dependent on", "-e bağımlı"), (r"rich in", "rich in", "bakımından zengin"),
    (r"essential (?:for|to|in)", "essential for/to", "için gerekli"), (r"vital (?:for|to|in)", "vital for/to", "için hayati"), (r"harmful to", "harmful to", "-e zararlı"), (r"immune to", "immune to", "-e bağışık"),
    (r"resistant to", "resistant to", "-e dirençli"), (r"prone to", "prone to", "-e yatkın"), (r"subject to", "subject to", "-e tabi"), (r"familiar with", "familiar with", "-e aşina"),
    (r"interested in", "interested in", "ile ilgili"), (r"opposed to", "opposed to", "-e karşı"), (r"(?:effect|effects|impact|influence) (?:of [a-z ]+ )?on", "effect/impact/influence on", "... üzerinde etki"),
    (r"(?:increase|rise|decrease|decline|reduction|change|fall|improvement) in", "rise/fall/change + in", "-de artış/azalış/değişim"), (r"(?:demand|need|desire|respect|passion) for", "demand/need/desire + for", "-e talep/ihtiyaç/istek"),
    (r"access to", "access to", "-e erişim"), (r"threat to", "threat to", "-e tehdit"), (r"solution to", "solution to", "-e çözüm"), (r"reaction to", "reaction to", "-e tepki"), (r"relationship between", "relationship between", "arasındaki ilişki"),
    (r"lack of", "lack of", "... eksikliği"), (r"source of", "source of", "... kaynağı"), (r"cause of", "cause of", "... nedeni"), (r"according to", "according to", "-e göre"), (r"such as", "such as", "gibi (örnek verir)"),
    (r"known (?:for|as)", "known for/as", "ile/olarak bilinen"), (r"participate(?:s|d)? in", "participate in", "-e katılmak"), (r"prevent(?:s|ed)? [a-z ]+ from", "prevent ... from", "... -mesini engellemek"),
]


def colloc(s):
    for pat, name, tr in COLLOC:
        if re.search(r"\b(?:" + pat + r")\b", s):
            return f"Edat kalıbı: '{name}' ({tr})"
    return None


def quantity(s):
    m = re.search(r"\bone of the\b", s)
    if m:
        return "'one of the + çoğul isim': özne 'one' olduğu için fiil tekildir"
    m = re.match(r"^(few|little)\b", s)
    if m:
        return f"Miktar sözcüğü: '{m.group(1)}' (a'sız) olumsuz anlam taşır (çok az, neredeyse hiç)"
    m = re.match(r"^(each|every)\b", s)
    if m:
        return f"'{m.group(1)}' + tekil isim + tekil fiil"
    m = re.match(r"^(?:most|many|some|all|both|several)\b", s)
    if m:
        return f"Miktar sözcüğü: '{m.group(0)}' çoğul isimle kullanılır, fiil de çoğuldur" if not re.search(r"^(?:most|some|all) of\b", s) else None
    return None


def load_overrides(path):
    out = {}
    try:
        for line in open(path, encoding="utf-8"):
            line = line.strip()
            if line and not line.startswith("#"):
                k, _, v = line.partition("|")
                out[int(k)] = v.strip()
    except FileNotFoundError:
        pass
    return out


def note(sentence):
    orig = sentence.replace("’", "'")
    s = orig.lower()
    res = []
    for pat, t in CONNECT:
        m = re.search(pat, s)
        if m:
            g = [m.group(0)] + list(m.groups())
            for i, x in enumerate(g):
                t = t.replace("{%d}" % i, x or "")
            res.append(t)
            if len(res) == 2:
                break
    special_that = any(k in x for x in res for k in ("that'", "subjunctive"))
    for f in (cond, relative, that_clause, wh_clause, passive, it_to, reduced, time_clause, compar, tense, verbals, infinitive):
        if len(res) >= 2:
            break
        if f is that_clause and special_that:
            continue
        if f is time_clause and any("soru değil" in x for x in res):
            continue
        if f is tense and any("Perfect Passive" in x for x in res):
            continue
        r = f(s)
        if r and not any(r[:18] == x[:18] for x in res):
            res.append(r)
    if not res:
        res.append(base_tense(s, orig))
        if res[0].startswith("Simple Present: genel"):
            q = quantity(s)
            if q:
                res.append(q)
    if len(res) < 2:
        c = colloc(s)
        if c:
            res.append(c)
    return ". ".join(res) + "."
