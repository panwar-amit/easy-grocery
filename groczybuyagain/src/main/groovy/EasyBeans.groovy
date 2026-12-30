import com.github.panwaramit.easy.groczy.buyagain.*
import com.github.panwaramit.easy.groczy.buyagain.web.*

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    groczyBuyAgain(BuyAgain)
    groczyBuyAgainController(BuyAgainController)
}

logger.info "[${extension.id}] beans registered"
