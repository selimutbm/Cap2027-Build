package org.example.cap.strength.data;

import org.example.cap.strength.domain.Measures.Profile;

/** Cap2027's hand-authored starter catalogue. IDs remain stable across revisions. */
final class Catalogue {
    static final String[] MUSCLES = {"Pectoraux","Dos","Épaules","Biceps","Triceps","Avant-bras",
        "Quadriceps","Ischio-jambiers","Fessiers","Mollets","Abdominaux","Lombaires","Cardio"};
    static final String[] EQUIPMENT = {"Barre","Haltères","Machine","Poulie","Poids du corps","Élastique","Kettlebell","Autre"};
    static final String[] ROWS = {
        "bench|Développé couché|Barre|Pectoraux|Triceps,Épaules|LOADED",
        "incline|Développé incliné|Haltères|Pectoraux|Épaules,Triceps|LOADED",
        "db-bench|Développé couché haltères|Haltères|Pectoraux|Triceps|LOADED",
        "fly|Écarté à la poulie|Poulie|Pectoraux|Épaules|LOADED",
        "push-up|Pompes|Poids du corps|Pectoraux|Triceps,Abdominaux|BODY",
        "dip|Dips|Poids du corps|Triceps|Pectoraux,Épaules|BODY",
        "dip-loaded|Dips lestés|Poids du corps|Triceps|Pectoraux|WEIGHTED",
        "dip-assisted|Dips assistés|Machine|Triceps|Pectoraux|ASSISTED",
        "ohp|Développé militaire|Barre|Épaules|Triceps,Abdominaux|LOADED",
        "db-ohp|Développé épaules assis|Haltères|Épaules|Triceps|LOADED",
        "arnold|Développé Arnold|Haltères|Épaules|Triceps|LOADED",
        "lateral|Élévations latérales|Haltères|Épaules||LOADED",
        "rear|Oiseau|Haltères|Épaules|Dos|LOADED",
        "face-pull|Tirage visage|Poulie|Épaules|Dos|LOADED",
        "pull-up|Tractions pronation|Poids du corps|Dos|Biceps,Avant-bras|BODY",
        "chin|Tractions supination|Poids du corps|Dos|Biceps|BODY",
        "pull-weighted|Tractions lestées|Poids du corps|Dos|Biceps|WEIGHTED",
        "pull-assisted|Tractions assistées|Machine|Dos|Biceps|ASSISTED",
        "pulldown|Tirage vertical|Poulie|Dos|Biceps|LOADED",
        "bb-row|Rowing barre|Barre|Dos|Biceps,Lombaires|LOADED",
        "db-row|Rowing unilatéral|Haltères|Dos|Biceps|LOADED",
        "low-row|Tirage horizontal|Poulie|Dos|Biceps|LOADED",
        "pullover|Pull-over à la poulie|Poulie|Dos|Pectoraux|LOADED",
        "curl|Curl barre|Barre|Biceps|Avant-bras|LOADED",
        "hammer|Curl marteau|Haltères|Biceps|Avant-bras|LOADED",
        "incline-curl|Curl incliné|Haltères|Biceps||LOADED",
        "pushdown|Extension triceps à la corde|Poulie|Triceps||LOADED",
        "overhead-tri|Extension triceps au-dessus de la tête|Haltères|Triceps||LOADED",
        "wrist-curl|Flexion de poignet|Haltères|Avant-bras||LOADED",
        "squat|Squat arrière|Barre|Quadriceps,Fessiers|Abdominaux,Lombaires|LOADED",
        "front-squat|Squat avant|Barre|Quadriceps|Fessiers,Abdominaux|LOADED",
        "goblet|Goblet squat|Kettlebell|Quadriceps|Fessiers,Abdominaux|LOADED",
        "split|Fente bulgare|Haltères|Quadriceps,Fessiers||LOADED",
        "lunge|Fentes alternées|Haltères|Quadriceps,Fessiers||LOADED",
        "press|Presse à cuisses|Machine|Quadriceps|Fessiers|LOADED",
        "leg-ext|Extension des jambes|Machine|Quadriceps||LOADED",
        "deadlift|Soulevé de terre|Barre|Fessiers,Ischio-jambiers|Dos,Lombaires|LOADED",
        "rdl|Soulevé de terre roumain|Barre|Ischio-jambiers,Fessiers|Lombaires|LOADED",
        "curl-leg|Flexion des jambes|Machine|Ischio-jambiers||LOADED",
        "hip|Hip thrust|Barre|Fessiers|Ischio-jambiers|LOADED",
        "glute-bridge|Pont fessier|Poids du corps|Fessiers|Ischio-jambiers|BODY",
        "abduction|Abduction de hanche|Élastique|Fessiers||REPS",
        "calf|Extensions mollets debout|Machine|Mollets||LOADED",
        "seated-calf|Extensions mollets assis|Machine|Mollets||LOADED",
        "plank|Planche|Poids du corps|Abdominaux|Épaules|TIME",
        "side-plank|Planche latérale|Poids du corps|Abdominaux|Épaules|TIME",
        "dead-bug|Dead bug|Poids du corps|Abdominaux||REPS",
        "leg-raise|Relevés de jambes suspendu|Poids du corps|Abdominaux|Avant-bras|BODY",
        "crunch|Crunch à la poulie|Poulie|Abdominaux||LOADED",
        "back-ext|Extensions lombaires|Poids du corps|Lombaires|Fessiers|BODY",
        "swing|Swing kettlebell|Kettlebell|Fessiers,Ischio-jambiers|Abdominaux|LOADED",
        "run|Course à pied|Autre|Cardio|Mollets,Quadriceps|DISTANCE",
        "rower|Rameur|Machine|Cardio|Dos,Quadriceps|DISTANCE",
        "cycle|Vélo stationnaire|Machine|Cardio|Quadriceps|DISTANCE",
        "jump-rope|Corde à sauter|Autre|Cardio|Mollets|TIME",
        "walk|Marche|Autre|Cardio|Fessiers,Mollets|DISTANCE"
    };

    private Catalogue() {}
}
