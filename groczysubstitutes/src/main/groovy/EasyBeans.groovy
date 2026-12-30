import com.github.panwaramit.easy.groczy.substitutes.*
import com.github.panwaramit.easy.groczy.substitutes.web.*

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    groczySubstitutes(Substitutes)
    groczySubstitutesController(SubstitutesController)
}

logger.info "[${extension.id}] beans registered"
